"""The messages this service reads and sends, as JSON with camelCase names, like the Java services."""

import json
from dataclasses import dataclass
from datetime import datetime
from uuid import UUID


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

    @staticmethod
    def from_dict(data: dict) -> "MedicalRecord":
        return MedicalRecord(
            id=UUID(data["id"]),
            appointment_id=UUID(data["appointmentId"]),
            doctor_id=UUID(data["doctorId"]),
            client_id=UUID(data["clientId"]),
            recommendation=data.get("recommendation"),
            documents=[
                MedicalRecordDocument.from_dict(document)
                for document in data.get("documents") or []
            ],
            created_at=datetime.fromisoformat(data["createdAt"]),
            updated_at=datetime.fromisoformat(data["updatedAt"]),
        )

    @staticmethod
    def from_json(body: bytes) -> "MedicalRecord":
        try:
            return MedicalRecord.from_dict(json.loads(body))
        except (ValueError, KeyError, TypeError, AttributeError) as ex:
            raise InvalidMessageError(f"Not a valid medical record: {ex!r}") from ex
