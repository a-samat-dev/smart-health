"""Analyzes a medical record. For now the result is mock data: the same each time for the same record."""

import json
import random
from dataclasses import dataclass
from datetime import UTC, datetime
from uuid import UUID

from sh_medical_record_analyzer.incoming_messages import MedicalRecord


@dataclass(frozen=True)
class MedicalRecordAnalysis:
    """What the analysis found, sent to sh-medical-record-service and sh-notification-service."""

    medical_record_id: UUID
    appointment_id: UUID
    doctor_id: UUID
    client_id: UUID
    # LOW, MEDIUM or HIGH.
    risk_level: str
    summary: str
    recommendations: list[str]
    analyzed_at: datetime

    def to_json(self) -> bytes:
        return json.dumps({
            "medicalRecordId": str(self.medical_record_id),
            "appointmentId": str(self.appointment_id),
            "doctorId": str(self.doctor_id),
            "clientId": str(self.client_id),
            "riskLevel": self.risk_level,
            "summary": self.summary,
            "recommendations": self.recommendations,
            "analyzedAt": self.analyzed_at.isoformat().replace("+00:00", "Z"),
        }).encode()


_SUMMARIES = {
    "LOW": "No signs of concern in this visit's record.",
    "MEDIUM": "Some findings in this visit's record are worth a follow-up.",
    "HIGH": "Findings in this visit's record need your doctor's attention soon.",
}

_RECOMMENDATIONS = [
    "Follow your doctor's recommendation.",
    "Drink enough water and sleep well.",
    "Book a follow-up visit in a month.",
    "Walk 30 minutes a day.",
    "Repeat the blood test in three months.",
]


async def analyze_medical_record(record: MedicalRecord) -> MedicalRecordAnalysis:
    # Seeded by the record, so analyzing it again gives the same result.
    rng = random.Random(record.id.int)
    risk_level = rng.choice(list(_SUMMARIES))
    documents = f" It has {len(record.documents)} document(s)." if record.documents else ""
    return MedicalRecordAnalysis(
        medical_record_id=record.id,
        appointment_id=record.appointment_id,
        doctor_id=record.doctor_id,
        client_id=record.client_id,
        risk_level=risk_level,
        summary=_SUMMARIES[risk_level] + documents,
        recommendations=rng.sample(_RECOMMENDATIONS, 2),
        analyzed_at=datetime.now(UTC),
    )
