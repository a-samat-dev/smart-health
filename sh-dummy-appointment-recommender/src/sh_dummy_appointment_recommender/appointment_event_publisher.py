"""Announces saved recommendations on RabbitMQ, as sh-medical-record-service announces saved medical records."""

import json

from aio_pika import DeliveryMode, Message
from aio_pika.abc import AbstractExchange

from sh_dummy_appointment_recommender import config
from sh_dummy_appointment_recommender.appointments import Appointment


class AppointmentEventPublisher:

    def __init__(self, exchange: AbstractExchange):
        self._exchange = exchange

    async def publish_recommendation_saved(self, appointment: Appointment, record: dict) -> None:
        """
        Sends the appointment's columns, named as sh-appointment-service's API names them, with the recommendation
        and when it was written, from the visit's medical record. Returns once RabbitMQ has confirmed it. Like
        sh-medical-record-service, it does not require a queue to take it: sh-notification-service reads them once
        it has bound its queue.
        """
        event = appointment.to_event() | {"recommendation": record["visitRecommendation"],
                                          "recommendedAt": record["visitRecommendedAt"]}
        await self._exchange.publish(
            Message(
                json.dumps(event).encode(),
                content_type="application/json",
                delivery_mode=DeliveryMode.PERSISTENT,
                message_id=f"{event['id']}:{event['recommendedAt']}",
            ),
            routing_key=config.APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY,
            mandatory=False,
        )
