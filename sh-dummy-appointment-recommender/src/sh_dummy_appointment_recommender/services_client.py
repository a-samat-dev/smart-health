"""Calls the services that own what this job needs: sh-doctor-service for the names of specializations, and
sh-medical-record-service, which keeps each visit's recommendation. Directly, not through the gateway."""

import httpx

from sh_dummy_appointment_recommender.appointments import Appointment
from sh_dummy_appointment_recommender.config import Settings


class ServicesClient:

    def __init__(self, settings: Settings, transport: httpx.AsyncBaseTransport | None = None):
        self._settings = settings
        self._transport = transport
        # The specializations are seeded data that hardly change, so they are kept once read.
        self._specializations: dict[int, str] = {}

    def _client(self, base_url: str) -> httpx.AsyncClient:
        return httpx.AsyncClient(base_url=base_url, timeout=self._settings.http_timeout, transport=self._transport)

    async def specialization_name(self, specialization_id: int) -> str:
        """Such as "Cardiologist"; read again from sh-doctor-service when the id is not known yet."""
        if specialization_id not in self._specializations:
            async with self._client(self._settings.doctor_service_url) as client:
                response = await client.get("/api/v1/specializations")
                response.raise_for_status()
                self._specializations = {item["id"]: item["name"] for item in response.json()}
        if specialization_id not in self._specializations:
            raise LookupError(f"sh-doctor-service has no specialization {specialization_id}")
        return self._specializations[specialization_id]

    async def set_visit_recommendation(self, appointment: Appointment, recommendation: str) -> dict | None:
        """
        Puts the recommendation on the visit's medical record, which sh-medical-record-service creates if the visit
        has none. Returns the record, or None if the visit already had a recommendation, such as from an earlier run
        that could not complete the appointment afterwards.
        """
        async with self._client(self._settings.medical_record_service_url) as client:
            response = await client.put(
                f"/internal/v1/appointments/{appointment.id}/medical-record/visit-recommendation",
                json={"doctorId": str(appointment.doctor_id), "clientId": str(appointment.client_id),
                      "recommendation": recommendation})
            if response.status_code == httpx.codes.CONFLICT:
                return None
            response.raise_for_status()
            return response.json()
