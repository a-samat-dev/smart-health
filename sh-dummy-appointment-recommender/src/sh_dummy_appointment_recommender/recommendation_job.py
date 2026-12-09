"""Writes recommendations for the booked appointments of the last hour, at the start of every hour.

Each run reads, straight from sh-appointment-service's database, the appointments that started in the last hour
(RECOMMENDATION_LOOKBACK_MINUTES) and are still BOOKED. For each, OpenAI writes a recommendation from the doctor's
specialization, named by sh-doctor-service, and the patient's notes. It is saved on the visit's medical record in
sh-medical-record-service, which keeps it; then the appointment becomes COMPLETED, with a row in its history, and
an event goes to RabbitMQ. Every step is retried with backoff; an appointment that still fails stays BOOKED and is
found again by the next run. A visit that has a recommendation already, from a run that could not complete its
appointment, keeps it: the appointment is only completed. A run can also be started by hand, through the API
(api.py); runs never overlap.
"""

import asyncio
import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from datetime import UTC, datetime, timedelta

import aio_pika
from aio_pika import ExchangeType
from aio_pika.abc import AbstractRobustConnection

from sh_dummy_appointment_recommender import config
from sh_dummy_appointment_recommender.appointment_event_publisher import AppointmentEventPublisher
from sh_dummy_appointment_recommender.appointment_repository import AppointmentRepository
from sh_dummy_appointment_recommender.appointments import Appointment
from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.recommendation_generator import RecommendationGenerator
from sh_dummy_appointment_recommender.retry import with_retry
from sh_dummy_appointment_recommender.services_client import ServicesClient

log = logging.getLogger(__name__)


class RecommendationJob:

    def __init__(self, settings: Settings, appointments: AppointmentRepository, services: ServicesClient,
                 generator: RecommendationGenerator, publisher: AppointmentEventPublisher):
        self._settings = settings
        self._appointments = appointments
        self._services = services
        self._generator = generator
        self._publisher = publisher
        # The scheduled runs and those started by hand take turns, so no appointment is sent to OpenAI twice.
        self._running = asyncio.Lock()

    async def run_once(self, now: datetime | None = None) -> int:
        """One pass; returns how many appointments got a recommendation. Waits for a run already going on."""
        async with self._running:
            return await self._run(now or datetime.now(UTC))

    async def _run(self, now: datetime) -> int:
        start_from = now - timedelta(minutes=self._settings.lookback_minutes)
        found = await with_retry(self._settings, "read appointments",
                                 lambda: self._appointments.find_booked(start_from, now))
        log.info("Found %d booked appointments since %s", len(found), start_from)
        done = 0
        for appointment in found:
            try:
                if await self._recommend(appointment):
                    done += 1
            except Exception as ex:
                log.error("Could not write a recommendation for appointment %s, leaving it for the next run: %s",
                          appointment.id, ex)
        return done

    async def _recommend(self, appointment: Appointment) -> bool:
        """Whether the appointment got a recommendation."""
        specialization = await with_retry(
            self._settings, f"look up specialization {appointment.specialization_id}",
            lambda: self._services.specialization_name(appointment.specialization_id))
        recommendation = await with_retry(self._settings, f"write a recommendation for {appointment.id}",
                                          lambda: self._generator.generate(appointment, specialization))
        record = await with_retry(self._settings, f"save the recommendation of {appointment.id}",
                                  lambda: self._services.set_visit_recommendation(appointment, recommendation))
        if record is None:
            log.info("The visit of appointment %s already has a recommendation; completing the appointment only",
                     appointment.id)
        completed = await with_retry(self._settings, f"complete appointment {appointment.id}",
                                     lambda: self._appointments.complete(appointment.id))
        if completed is None:
            # Rare: the patient or doctor cancelled while the recommendation was written. The record keeps it, but
            # the patient is not told about advice for a visit that did not take place.
            log.info("Appointment %s was cancelled or completed in the meantime; not announcing it", appointment.id)
            return False
        if record is None:
            return False
        try:
            await with_retry(self._settings, f"announce the recommendation of {appointment.id}",
                             lambda: self._publisher.publish_recommendation_saved(completed, record))
        except Exception as ex:
            # The recommendation is saved, so the next run will not write another; the event is lost, as
            # sh-medical-record-service loses one when RabbitMQ stays unreachable.
            log.error("Saved the recommendation of appointment %s but could not announce it: %s", appointment.id, ex)
            return True
        log.info("Wrote a recommendation for appointment %s", appointment.id)
        return True

    async def run_scheduled(self) -> None:
        """A run the schedule starts; a failure is logged, and the next run comes at the next scheduled time."""
        try:
            await self.run_once()
        except Exception as ex:
            log.error("The scheduled run failed: %s", ex)

    @staticmethod
    @asynccontextmanager
    async def connected(settings: Settings, stop: asyncio.Event) -> AsyncIterator["RecommendationJob | None"]:
        """The job, once RabbitMQ answers; None if stop is set first."""
        connection = await _connect(settings, stop)
        if connection is None:
            yield None
            return
        async with connection:
            channel = await connection.channel(publisher_confirms=True)
            exchange = await channel.declare_exchange(config.APPOINTMENTS_EXCHANGE, ExchangeType.TOPIC, durable=True)
            yield RecommendationJob(settings, AppointmentRepository(settings.db_conninfo), ServicesClient(settings),
                                    RecommendationGenerator(settings), AppointmentEventPublisher(exchange))


async def _connect(settings: Settings, stop: asyncio.Event) -> AbstractRobustConnection | None:
    """Waits for RabbitMQ with growing pauses, up to retry_max_delay, until it answers or stop is set."""
    delay = settings.retry_initial_delay
    while not stop.is_set():
        try:
            return await aio_pika.connect_robust(settings.rabbitmq_url)
        except Exception as ex:
            log.warning("Cannot reach RabbitMQ, trying again in %.1fs: %s", delay, ex)
            try:
                await asyncio.wait_for(stop.wait(), delay)
            except TimeoutError:
                pass
            delay = min(delay * settings.retry_multiplier, settings.retry_max_delay)
    return None
