import json
import uuid
from datetime import datetime

import pytest

from sh_medical_record_analyzer.incoming_messages import InvalidMessageError, MedicalRecord

RECORD_ID = uuid.uuid4()

# What sh-medical-record-service sends: the whole record, as its API returns it.
RECORD = {
    "id": str(RECORD_ID),
    "appointmentId": str(uuid.uuid4()),
    "doctorId": str(uuid.uuid4()),
    "clientId": str(uuid.uuid4()),
    "recommendation": "Rest",
    "requestId": str(uuid.uuid4()),
    "requestedAt": "2026-11-14T10:00:00Z",
    "timeZone": "Asia/Almaty",
    "documents": [{"id": str(uuid.uuid4()), "fileName": "blood-test.pdf", "contentType": "application/pdf",
                   "fileSize": 19, "createdAt": "2026-11-11T12:00:00.123456Z"}],
    "createdAt": "2026-11-11T12:00:00.123456Z",
    "updatedAt": "2026-11-11T12:05:00Z",
}


def test_reads_the_whole_record():
    record = MedicalRecord.from_json(json.dumps(RECORD).encode())

    assert record.id == RECORD_ID
    assert str(record.appointment_id) == RECORD["appointmentId"]
    assert str(record.doctor_id) == RECORD["doctorId"]
    assert str(record.client_id) == RECORD["clientId"]
    assert record.recommendation == "Rest"
    assert [d.file_name for d in record.documents] == ["blood-test.pdf"]
    assert record.documents[0].file_size == 19
    assert record.updated_at == datetime.fromisoformat("2026-11-11T12:05:00+00:00")


def test_a_record_may_have_no_documents():
    record = MedicalRecord.from_json(json.dumps({**RECORD, "documents": []}).encode())

    assert record.time_zone == "Asia/Almaty"
    assert record.documents == []


@pytest.mark.parametrize("body", [b"not json", b"[]", b"{}", json.dumps({**RECORD, "id": "not-a-uuid"}).encode(),
                                  json.dumps({k: v for k, v in RECORD.items() if k != "clientId"}).encode(),
                                  json.dumps({"medicalRecordId": str(RECORD_ID)}).encode()])
def test_refuses_anything_else(body):
    with pytest.raises(InvalidMessageError):
        MedicalRecord.from_json(body)


@pytest.mark.parametrize("changes", [
    {"recommendation": None}, {"recommendation": " "}, {"recommendation": "word " * 4001},
    {"timeZone": "not/a-zone"}, {"requestedAt": "2026-11-14T10:00:00"}, {"requestId": "bad"},
])
def test_rejects_invalid_analysis_requests(changes):
    with pytest.raises(InvalidMessageError):
        MedicalRecord.from_json(json.dumps({**RECORD, **changes}).encode())
