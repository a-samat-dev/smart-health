import json
import uuid

import httpx
import pytest

from fakes import appointment_row

from sh_dummy_appointment_recommender.appointments import Appointment
from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.services_client import ServicesClient

SETTINGS = Settings(doctor_service_url="http://doctor-service", medical_record_service_url="http://medical-record-service")


class Services:
    """Answers as sh-doctor-service and sh-medical-record-service do, and remembers the requests."""

    def __init__(self, record_status: int = 201):
        self.requests: list[httpx.Request] = []
        self.record_status = record_status

    def handle(self, request: httpx.Request) -> httpx.Response:
        self.requests.append(request)
        if request.url.host == "doctor-service" and request.url.path == "/api/v1/specializations":
            return httpx.Response(200, json=[{"id": 3, "name": "Cardiologist"}, {"id": 5, "name": "Dermatologist"}])
        if request.url.host == "medical-record-service":
            body = json.loads(request.content)
            return httpx.Response(self.record_status, json={"visitRecommendation": body["recommendation"],
                                                            "visitRecommendedAt": "2026-12-08T10:00:00Z"})
        return httpx.Response(404)


def client_for(services: Services) -> ServicesClient:
    return ServicesClient(SETTINGS, httpx.MockTransport(services.handle))


async def test_names_specializations_and_reads_them_once():
    services = Services()
    client = client_for(services)

    assert await client.specialization_name(3) == "Cardiologist"
    assert await client.specialization_name(5) == "Dermatologist"
    assert len(services.requests) == 1


async def test_fails_for_a_specialization_the_doctor_service_does_not_know():
    with pytest.raises(LookupError):
        await client_for(Services()).specialization_name(99)


async def test_puts_the_recommendation_on_the_visits_medical_record():
    services = Services()
    appointment = Appointment.from_row(appointment_row())

    record = await client_for(services).set_visit_recommendation(appointment, "Drink enough water.")

    assert record["visitRecommendation"] == "Drink enough water."
    [request] = services.requests
    assert request.method == "PUT"
    assert request.url.path == f"/internal/v1/appointments/{appointment.id}/medical-record/visit-recommendation"
    assert json.loads(request.content) == {"doctorId": str(appointment.doctor_id),
                                           "clientId": str(appointment.client_id),
                                           "recommendation": "Drink enough water."}


async def test_returns_none_when_the_visit_has_a_recommendation_already():
    appointment = Appointment.from_row(appointment_row(id=uuid.uuid4()))

    assert await client_for(Services(record_status=409)).set_visit_recommendation(appointment, "Rest.") is None


async def test_raises_when_the_medical_record_service_fails():
    appointment = Appointment.from_row(appointment_row())

    with pytest.raises(httpx.HTTPStatusError):
        await client_for(Services(record_status=503)).set_visit_recommendation(appointment, "Rest.")
