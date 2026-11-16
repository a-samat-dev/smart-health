"""The messages this service reads and sends, as JSON with camelCase names, like the Java services."""

import json
from dataclasses import dataclass
from datetime import datetime
from uuid import UUID
from zoneinfo import ZoneInfo


class InvalidMessageError(ValueError):
    """A message that retrying cannot fix, such as one that is not JSON or has no record id."""


@dataclass(frozen=True)
class MedicalRecordDocument:
    """A document attached to a record, such as a blood test; its file stays in sh-medical-record-service."""

    id: UUID
    file_name: str
    content_type: str
    file_size: int
    created_at: datetime

    @staticmethod
    def from_dict(data: dict) -> "MedicalRecordDocument":
        return MedicalRecordDocument(
            id=UUID(data["id"]),
            file_name=data["fileName"],
            content_type=data["contentType"],
            file_size=int(data["fileSize"]),
            created_at=datetime.fromisoformat(data["createdAt"]),
        )


@dataclass(frozen=True)
class MedicalRecord:
    """A visit's medical record, whole, as sh-medical-record-service's API returns it."""

    id: UUID
    appointment_id: UUID
    doctor_id: UUID
    # The visit's patient.
    client_id: UUID
    recommendation: str | None
    # Oldest first.
    documents: list[MedicalRecordDocument]
    created_at: datetime
    updated_at: datetime
    request_id: UUID
    requested_at: datetime
    time_zone: str

    @staticmethod
    def from_dict(data: dict) -> "MedicalRecord":
        recommendation = data.get("recommendation")
        if not isinstance(recommendation, str) or not recommendation.strip() or len(recommendation.split()) > 4000:
            raise ValueError("A doctor's recommendation of at most 4000 words is required")
        time_zone = data.get("timeZone", "UTC")
        ZoneInfo(time_zone)
        requested_at = datetime.fromisoformat(data["requestedAt"])
        updated_at = datetime.fromisoformat(data["updatedAt"])
        if requested_at.tzinfo is None or updated_at.tzinfo is None:
            raise ValueError("Request and record timestamps must include a time zone")
        return MedicalRecord(
            id=UUID(data["id"]),
            appointment_id=UUID(data["appointmentId"]),
            doctor_id=UUID(data["doctorId"]),
            client_id=UUID(data["clientId"]),
            recommendation=recommendation,
            documents=[
                MedicalRecordDocument.from_dict(document)
                for document in data.get("documents") or []
            ],
            created_at=datetime.fromisoformat(data["createdAt"]),
            updated_at=updated_at,
            request_id=UUID(data["requestId"]),
            requested_at=requested_at,
            time_zone=time_zone,
        )

    @staticmethod
    def from_json(body: bytes) -> "MedicalRecord":
        try:
            return MedicalRecord.from_dict(json.loads(body))
        except (ValueError, KeyError, TypeError, AttributeError) as ex:
            raise InvalidMessageError(f"Not a valid medical record: {ex!r}") from ex
