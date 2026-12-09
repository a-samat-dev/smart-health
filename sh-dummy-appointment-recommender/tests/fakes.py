"""Stand-ins for the appointments database, OpenAI and RabbitMQ, so the job's tests send no data anywhere."""

import json
import uuid
from datetime import UTC, datetime
from types import SimpleNamespace

from langchain_core.messages import AIMessage

from sh_dummy_appointment_recommender.appointments import Appointment


def appointment_row(**changes) -> dict:
    """A row of sh-appointment-service's appointments table."""
    return {"id": uuid.uuid4(), "doctor_id": uuid.uuid4(), "client_id": uuid.uuid4(), "specialization_id": 3,
            "clinic_id": None, "start_time": datetime(2026, 12, 8, 9, 30, tzinfo=UTC),
            "end_time": datetime(2026, 12, 8, 10, tzinfo=UTC), "notes": "Chest pain when climbing stairs",
            "status": "BOOKED", "created_at": datetime(2026, 12, 1, 10, tzinfo=UTC),
            "updated_at": datetime(2026, 12, 1, 10, tzinfo=UTC), **changes}


class Failing:
    """Fails the first `failures` calls, like a dropped connection."""

    def __init__(self, failures: int = 0):
        self.failures = failures

    def _maybe_fail(self):
        if self.failures:
            self.failures -= 1
            raise ConnectionError("The service is down")


class FakeRepository(Failing):
    """Holds rows like the appointments table."""

    def __init__(self, rows: list[dict], failures: int = 0):
        super().__init__(failures)
        self.rows = {row["id"]: row for row in rows}
        self.periods = []
        self.completed = []

    async def find_booked(self, start_from, start_to):
        self._maybe_fail()
        self.periods.append((start_from, start_to))
        return [Appointment.from_row(row) for row in self.rows.values() if row["status"] == "BOOKED"]

    async def complete(self, appointment_id):
        self._maybe_fail()
        self.completed.append(appointment_id)
        row = self.rows[appointment_id]
        if row["status"] != "BOOKED":
            return None
        row.update(status="COMPLETED", updated_at=datetime(2026, 12, 8, 10, tzinfo=UTC))
        return Appointment.from_row(row)


class FakeServices(Failing):
    """sh-doctor-service's specializations and sh-medical-record-service's records, by appointment id."""

    def __init__(self, failures: int = 0):
        super().__init__(failures)
        self.specializations = {3: "Cardiologist"}
        self.records = {}

    async def specialization_name(self, specialization_id):
        self._maybe_fail()
        return self.specializations[specialization_id]

    async def set_visit_recommendation(self, appointment, recommendation):
        self._maybe_fail()
        if appointment.id in self.records:
            return None
        self.records[appointment.id] = {"appointmentId": str(appointment.id), "visitRecommendation": recommendation,
                                        "visitRecommendedAt": "2026-12-08T10:00:00Z"}
        return self.records[appointment.id]


class FakeExchange:
    """Fails the first `failures` publishes, like RabbitMQ refusing them."""

    def __init__(self, failures: int = 0):
        self.failures = failures
        self.published = []

    async def publish(self, message, routing_key, mandatory=True):
        if self.failures:
            self.failures -= 1
            raise ConnectionError("RabbitMQ is down")
        self.published.append((routing_key, json.loads(message.body), message))


class FakeOpenAI:
    """A stand-in for the LangChain chat model: answers with the given recommendation, and remembers the messages
    it was sent."""

    def __init__(self, recommendation: str | None = "Walk 30 minutes a day and follow your doctor's advice.",
                 refusal: str | None = None):
        self.calls = []
        self._recommendation = recommendation
        self._refusal = refusal

    def with_structured_output(self, schema, **options):
        async def ainvoke(messages):
            self.calls.append(messages)
            parsed = schema(recommendation=self._recommendation) if self._recommendation is not None else None
            raw = AIMessage(content="", additional_kwargs={"refusal": self._refusal} if self._refusal else {})
            return {"raw": raw, "parsed": parsed, "parsing_error": None}
        return SimpleNamespace(ainvoke=ainvoke)
