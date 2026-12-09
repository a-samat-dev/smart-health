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
    """The parts of an appointment this job uses; `row` is all of it, as the database returned it. The table keeps
    only ids: the names of the doctor, patient, specialization and clinic belong to the services that own them."""

    id: UUID
    doctor_id: UUID
    client_id: UUID
    specialization_id: int
    # What the patient wrote when booking, such as their complaints; may be empty.
    notes: str | None
    row: dict

    @staticmethod
    def from_row(row: dict) -> "Appointment":
        return Appointment(id=row["id"], doctor_id=row["doctor_id"], client_id=row["client_id"],
                           specialization_id=row["specialization_id"], notes=row["notes"], row=row)

    def to_event(self) -> dict:
        """The appointment's columns as sh-appointment-service's API names them: camelCase, UTC instants."""
        return {_camel_case(name): _to_json_value(value) for name, value in self.row.items()}
