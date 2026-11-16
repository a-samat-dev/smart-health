import json
import uuid
from datetime import UTC, datetime
from unittest.mock import AsyncMock

import pytest

from sh_medical_record_analyzer.config import MEDICAL_RECORD_ANALYZED_ROUTING_KEY, Settings
from sh_medical_record_analyzer.medical_record_listener import Worker, backoff_delays
from sh_medical_record_analyzer.incoming_messages import MedicalRecord
from sh_medical_record_analyzer.medical_record_analyzer import MedicalRecordAnalysis, AnalysisContent
from sh_medical_record_analyzer.medical_record_notification_publisher import MedicalRecordNotificationPublisher

SETTINGS = Settings(rabbitmq_url="amqp://unused", prefetch_count=1, max_attempts=3, retry_initial_delay=0.01,
                    retry_multiplier=2, retry_max_delay=0.05, log_level="INFO")


class FakeMessage:
    def __init__(self, body: bytes):
        self.body = body
        self.message_id = "test"
        self.acked = False
        self.rejected_with_requeue = None

    async def ack(self):
        self.acked = True

    async def reject(self, requeue=False):
        self.rejected_with_requeue = requeue


class FakeExchange:
    """Fails the first `failures` publishes with `error`, like RabbitMQ refusing them."""

    def __init__(self, failures=0, error=ConnectionError("RabbitMQ is down")):
        self.failures = failures
        self.error = error
        self.published = []

    async def publish(self, message, routing_key):
        if self.failures:
            self.failures -= 1
            raise self.error
        self.published.append((routing_key, json.loads(message.body)))


def record_json(**changes) -> tuple[dict, bytes]:
    """What sh-medical-record-service sends: the whole record."""
    record = {"id": str(uuid.uuid4()), "appointmentId": str(uuid.uuid4()), "doctorId": str(uuid.uuid4()),
              "clientId": str(uuid.uuid4()), "recommendation": "Rest", "documents": [],
              "requestId": str(uuid.uuid4()), "requestedAt": "2026-11-14T10:00:00Z",
              "timeZone": "Asia/Almaty", "createdAt": "2026-11-11T12:00:00Z", "updatedAt": "2026-11-11T12:00:00Z", **changes}
    return record, json.dumps(record).encode()


def worker_with(exchange) -> Worker:
    analyzer = AsyncMock()
    async def analyze(record):
        return MedicalRecordAnalysis(record, AnalysisContent(recommendation="Rest as your doctor advised.",
                                                              notifications=[]), datetime.now(UTC))
    analyzer.analyze.side_effect = analyze
    return Worker(SETTINGS, MedicalRecordNotificationPublisher(exchange), analyzer)


async def test_analyzes_the_record_and_sends_the_result():
    exchange = FakeExchange()
    record, body = record_json()
    message = FakeMessage(body)

    await worker_with(exchange).handle(message)

    assert message.acked
    [(routing_key, sent)] = exchange.published
    assert routing_key == MEDICAL_RECORD_ANALYZED_ROUTING_KEY
    assert {k: sent[k] for k in ("medicalRecordId", "appointmentId", "doctorId", "clientId")} == {
        "medicalRecordId": record["id"], "appointmentId": record["appointmentId"],
        "doctorId": record["doctorId"], "clientId": record["clientId"]}
    assert sent["recommendation"]
    assert sent["notifications"] == []
    assert sent["requestId"] == record["requestId"]
    assert sent["analyzedAt"].endswith("Z")


async def test_gives_the_same_result_for_the_same_record():
    exchange = FakeExchange()
    _, body = record_json()

    await worker_with(exchange).handle(FakeMessage(body))
    await worker_with(exchange).handle(FakeMessage(body))

    [(_, first), (_, second)] = exchange.published
    assert (first["recommendation"], first["notifications"]) == (second["recommendation"], second["notifications"])


async def test_retries_until_sending_works():
    exchange = FakeExchange(failures=2)
    message = FakeMessage(record_json()[1])

    worker = worker_with(exchange)
    await worker.handle(message)

    assert message.acked
    assert worker._analyzer.analyze.await_count == 1
    assert len(exchange.published) == 1


async def test_moves_a_record_to_the_dead_letter_queue_when_every_attempt_fails():
    exchange = FakeExchange(failures=SETTINGS.max_attempts)
    message = FakeMessage(record_json()[1])

    await worker_with(exchange).handle(message)

    assert not message.acked
    assert message.rejected_with_requeue is False
    assert exchange.published == []


async def test_says_what_to_do_when_no_queue_takes_the_result(caplog):
    exchange = FakeExchange(failures=SETTINGS.max_attempts,
                            error=RuntimeError("Basic.Return(reply_code=312, reply_text='NO_ROUTE')"))
    message = FakeMessage(record_json()[1])

    await worker_with(exchange).handle(message)

    assert message.rejected_with_requeue is False
    [gave_up] = [r for r in caplog.records if "Gave up" in r.getMessage()]
    assert "Start sh-medical-record-service and sh-notification-service" in gave_up.getMessage()


@pytest.mark.parametrize("body", [b"not json", b"{}", b"[]", record_json(id="not-a-uuid")[1]])
async def test_moves_a_message_that_is_not_a_record_to_the_dead_letter_queue_at_once(body):
    exchange = FakeExchange()
    message = FakeMessage(body)

    await worker_with(exchange).handle(message)

    assert message.rejected_with_requeue is False
    assert exchange.published == []


def test_backs_off_exponentially_up_to_the_maximum():
    settings = Settings(rabbitmq_url="", prefetch_count=1, max_attempts=6, retry_initial_delay=1,
                        retry_multiplier=2, retry_max_delay=10, log_level="INFO")
    assert backoff_delays(settings) == [1, 2, 4, 8, 10]


async def test_retries_an_openai_failure_and_then_publishes():
    exchange = FakeExchange()
    worker = worker_with(exchange)
    record, body = record_json()
    result = MedicalRecordAnalysis(MedicalRecord.from_json(body),
                                   AnalysisContent(recommendation="Rest.", notifications=[]), datetime.now(UTC))
    worker._analyzer.analyze.side_effect = [ConnectionError("OpenAI unavailable"), result]
    message = FakeMessage(body)
    await worker.handle(message)
    assert message.acked
    assert worker._analyzer.analyze.await_count == 2
    assert len(exchange.published) == 1
