"""Sends analyses to RabbitMQ, for sh-medical-record-service to store and sh-notification-service to tell the patient."""

from aio_pika import DeliveryMode, Message
from aio_pika.abc import AbstractExchange

from sh_medical_record_analyzer import config
from sh_medical_record_analyzer.medical_record_analyzer import MedicalRecordAnalysis


class MedicalRecordNotificationPublisher:

    def __init__(self, exchange: AbstractExchange):
        self._exchange = exchange

    async def publish(self, analysis: MedicalRecordAnalysis) -> None:
        """Returns once RabbitMQ has confirmed it; raises if it refused it, such as when no queue takes it."""
        await self._exchange.publish(
            Message(
                analysis.to_json(),
                content_type="application/json",
                delivery_mode=DeliveryMode.PERSISTENT,
                message_id=str(analysis.record.request_id),
            ),
            routing_key=config.MEDICAL_RECORD_ANALYZED_ROUTING_KEY,
        )
