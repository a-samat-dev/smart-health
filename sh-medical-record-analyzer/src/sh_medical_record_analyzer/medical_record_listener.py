"""Reads the medical records patients asked to analyze from RabbitMQ, analyzes them and sends the results back.

sh-medical-record-service sends each record whole. A record that fails, such as when sending the result does, is
retried with exponential backoff and then moved to the dead-letter queue, as is a message that retrying cannot
fix, such as one that is not a medical record. A lost connection is restored by aio-pika's robust connection,
which also declares the queues again.
"""

import asyncio
import logging

import aio_pika
from aio_pika import ExchangeType
from aio_pika.abc import AbstractIncomingMessage, AbstractRobustConnection

from sh_medical_record_analyzer import config
from sh_medical_record_analyzer.config import Settings
from sh_medical_record_analyzer.incoming_messages import InvalidMessageError, MedicalRecord
from sh_medical_record_analyzer.medical_record_analyzer import MedicalRecordAnalyzer
from sh_medical_record_analyzer.medical_record_notification_publisher import MedicalRecordNotificationPublisher

log = logging.getLogger(__name__)


def _is_unroutable(ex: Exception) -> bool:
    """Whether RabbitMQ returned the result because no queue is bound to its routing key."""
    return "NO_ROUTE" in str(ex)


def backoff_delays(settings: Settings) -> list[float]:
    """The pauses between attempts: retry_initial_delay, growing by retry_multiplier, at most retry_max_delay."""
    return [min(settings.retry_initial_delay * settings.retry_multiplier ** n, settings.retry_max_delay)
            for n in range(settings.max_attempts - 1)]


class Worker:

    def __init__(self, settings: Settings, publisher: MedicalRecordNotificationPublisher | None = None,
                 analyzer: MedicalRecordAnalyzer | None = None):
        self._settings = settings
        self._publisher = publisher
        self._analyzer = analyzer or MedicalRecordAnalyzer(settings)

    async def handle(self, message: AbstractIncomingMessage) -> None:
        """Analyzes one record; acknowledges it once the result is sent, or rejects it to the dead-letter queue."""
        try:
            record = MedicalRecord.from_json(message.body)
        except InvalidMessageError as ex:
            log.error("Moving message %s to the dead-letter queue, as retrying cannot fix it: %s",
                      message.message_id, ex)
            await message.reject(requeue=False)
            return

        delays = backoff_delays(self._settings)
        analysis = None
        for attempt in range(1, self._settings.max_attempts + 1):
            try:
                # A failed RabbitMQ publish retries the same result, without paying for another OpenAI call.
                if analysis is None:
                    analysis = await self._analyzer.analyze(record)
                await self._publisher.publish(analysis)
            except Exception as ex:
                if attempt == self._settings.max_attempts:
                    hint = (" Start sh-medical-record-service and sh-notification-service once, so their queues "
                            "exist, then move it back from the dead-letter queue."
                            if _is_unroutable(ex) else "")
                    log.error("Gave up on medical record %s after %d attempts, moving it to the dead-letter queue: "
                              "%s.%s", record.id, attempt, ex, hint)
                    await message.reject(requeue=False)
                    return
                delay = delays[attempt - 1]
                log.warning("Attempt %d for medical record %s failed, retrying in %.1fs: %s", attempt, record.id,
                            delay, ex)
                await asyncio.sleep(delay)
            else:
                break
        await message.ack()
        log.info("Analyzed medical record %s of appointment %s", record.id, record.appointment_id)

    async def run(self, stop: asyncio.Event) -> None:
        """Reads records until stop is set."""
        connection = await self._connect(stop)
        if connection is None:
            return
        async with connection:
            # Publisher confirms, and a returned (unroutable) result raises instead of being dropped.
            channel = await connection.channel(publisher_confirms=True, on_return_raises=True)
            await channel.set_qos(prefetch_count=self._settings.prefetch_count)
            exchange = await channel.declare_exchange(config.MEDICAL_RECORDS_EXCHANGE, ExchangeType.TOPIC,
                                                      durable=True)
            await channel.declare_queue(config.MEDICAL_RECORD_ANALYSIS_REQUESTED_DEAD_LETTER_QUEUE, durable=True)
            # Rejected messages go through the default exchange straight to the dead-letter queue.
            queue = await channel.declare_queue(config.MEDICAL_RECORD_ANALYSIS_REQUESTED_QUEUE, durable=True,
                                                arguments={
                                                    "x-dead-letter-exchange": "",
                                                    "x-dead-letter-routing-key":
                                                        config.MEDICAL_RECORD_ANALYSIS_REQUESTED_DEAD_LETTER_QUEUE,
                                                })
            await queue.bind(exchange, config.MEDICAL_RECORD_ANALYSIS_REQUESTED_ROUTING_KEY)
            self._publisher = MedicalRecordNotificationPublisher(exchange)

            tag = await queue.consume(self.handle)
            log.info("Waiting for medical records on %s", config.MEDICAL_RECORD_ANALYSIS_REQUESTED_QUEUE)
            await stop.wait()
            await queue.cancel(tag)
            log.info("Stopped")

    async def _connect(self, stop: asyncio.Event) -> AbstractRobustConnection | None:
        """Waits for RabbitMQ with growing pauses, up to retry_max_delay, until it answers or stop is set."""
        delay = self._settings.retry_initial_delay
        while not stop.is_set():
            try:
                return await aio_pika.connect_robust(self._settings.rabbitmq_url)
            except Exception as ex:
                log.warning("Cannot reach RabbitMQ, trying again in %.1fs: %s", delay, ex)
                try:
                    await asyncio.wait_for(stop.wait(), delay)
                except TimeoutError:
                    pass
                delay = min(delay * self._settings.retry_multiplier, self._settings.retry_max_delay)
        return None
