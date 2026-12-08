"""Stand-ins for the appointments database, OpenAI and RabbitMQ, so the job's tests send no data anywhere."""

import json
import uuid
from datetime import UTC, datetime
from types import SimpleNamespace

from sh_dummy_appointment_recommender.appointments import Appointment


def appointment_row(**changes) -> dict:
    """A row of sh-appointment-service's appointments table."""
    return {"id": uuid.uuid4(), "doctor_id": uuid.uuid4(), "doctor_name": "Aigerim Nurlanova",
            "client_id": uuid.uuid4(), "client_name": "Dana Omarova", "specialization_id": 3,
            "specialization_name": "Cardiologist", "clinic_id": None, "clinic_name": None,
            "start_time": datetime(2026, 12, 8, 9, 30, tzinfo=UTC), "end_time": datetime(2026, 12, 8, 10, tzinfo=UTC),
            "notes": "Chest pain when climbing stairs", "status": "BOOKED", "recommendation": None,
            "recommended_at": None, "created_at": datetime(2026, 12, 1, 10, tzinfo=UTC),
            "updated_at": datetime(2026, 12, 1, 10, tzinfo=UTC), **changes}


class FakeRepository:
    """Holds rows like the appointments table; fails the first `failures` calls, like a dropped connection."""

    def __init__(self, rows: list[dict], failures: int = 0):
        self.rows = {row["id"]: row for row in rows}
        self.failures = failures
        self.periods = []
        self.saves = []

    def _maybe_fail(self):
        if self.failures:
            self.failures -= 1
            raise ConnectionError("PostgreSQL is down")

    async def find_booked_without_recommendation(self, start_from, start_to):
        self._maybe_fail()
        self.periods.append((start_from, start_to))
        return [Appointment.from_row(row) for row in self.rows.values()
                if row["status"] == "BOOKED" and row["recommendation"] is None]

    async def save_recommendation(self, appointment_id, recommendation):
        self._maybe_fail()
        self.saves.append(appointment_id)
        row = self.rows[appointment_id]
        if row["status"] != "BOOKED" or row["recommendation"] is not None:
            return None
        row.update(recommendation=recommendation, recommended_at=datetime(2026, 12, 8, 10, tzinfo=UTC))
        return Appointment.from_row(row)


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
    """Answers chat.completions.parse with the given recommendation, and remembers what it was sent."""

    def __init__(self, recommendation: str | None = "Walk 30 minutes a day and follow your doctor's advice.",
                 refusal: str | None = None):
        self.calls = []
        self.chat = SimpleNamespace(completions=SimpleNamespace(parse=self._parse))
        self._recommendation = recommendation
        self._refusal = refusal

    async def _parse(self, **kwargs):
        self.calls.append(kwargs)
        parsed = None
        if self._recommendation is not None:
            parsed = kwargs["response_format"](recommendation=self._recommendation)
        message = SimpleNamespace(parsed=parsed, refusal=self._refusal)
        return SimpleNamespace(choices=[SimpleNamespace(message=message)])
