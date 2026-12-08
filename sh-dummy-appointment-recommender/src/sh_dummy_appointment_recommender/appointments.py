"""Appointments as rows of sh-appointment-service's appointments table."""

from dataclasses import dataclass
from datetime import UTC, datetime
from uuid import UUID


def _to_json_value(value):
    if isinstance(value, UUID):
        return str(value)
    if isinstance(value, datetime):
        # Like Java's Instant: UTC with a Z.
        return value.astimezone(UTC).isoformat().replace("+00:00", "Z")
    return value


def _camel_case(name: str) -> str:
    first, *rest = name.split("_")
    return first + "".join(part.capitalize() for part in rest)


@dataclass(frozen=True)
class Appointment:
    """The parts of an appointment this job uses; `row` is all of it, as the database returned it."""

    id: UUID
    specialization_name: str
    # What the patient wrote when booking, such as their complaints; may be empty.
    notes: str | None
    row: dict

    @staticmethod
    def from_row(row: dict) -> "Appointment":
        return Appointment(id=row["id"], specialization_name=row["specialization_name"], notes=row["notes"], row=row)

    def to_event(self) -> dict:
        """The appointment as sh-appointment-service's API returns it: camelCase names, UTC instants."""
        return {_camel_case(name): _to_json_value(value) for name, value in self.row.items()}
