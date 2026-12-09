"""What the assistant can look up: the user's profile, appointments, visit records and documents.

Each tool calls a service's public API as the signed-in user, with the X-User-Id and X-User-Roles headers the gateway
would pass, so the services' own access rules apply: the assistant sees only what the user could see in the app. The
user comes from the run's context, never from the model, so a question cannot make it read someone else's data.
"""

import json
import logging
import uuid
from dataclasses import dataclass
from datetime import UTC, date, datetime, time
from typing import Literal

import httpx
from langchain.tools import ToolRuntime, tool
from langchain_core.tools import BaseTool

from sh_chatbot_service.config import Settings

log = logging.getLogger(__name__)

AppointmentStatus = Literal["RESERVED", "BOOKED", "CANCELLED_BY_PATIENT", "CANCELLED_BY_DOCTOR", "COMPLETED"]


@dataclass(frozen=True)
class User:
    """Who is asking, from the gateway's headers."""
    id: str
    roles: str


def build_tools(settings: Settings, http: httpx.AsyncClient) -> list[BaseTool]:

    async def get(runtime: ToolRuntime[User], url: str, params: dict | None = None) -> dict | list | str:
        """The response's JSON, or a sentence for the model saying why there is none."""
        user = runtime.context
        try:
            response = await http.get(url, params={k: v for k, v in (params or {}).items() if v is not None},
                                      headers={"X-User-Id": user.id, "X-User-Roles": user.roles})
        except httpx.HTTPError as ex:
            log.warning("Could not reach %s: %s", url, type(ex).__name__)
            return "The service could not be reached; tell the user to try again in a few minutes."
        if response.status_code == 404:
            return "Nothing was found."
        if response.status_code == 403:
            return "The user has no access to this."
        if response.is_error:
            log.warning("%s answered %d", url, response.status_code)
            return "The service failed; tell the user to try again in a few minutes."
        return response.json()

    @tool
    async def get_my_profile(runtime: ToolRuntime[User]) -> str:
        """The user's own profile: name, date of birth, whether they are under 18, and when they joined."""
        user = await get(runtime, f"{settings.user_service_url}/api/v1/users/{runtime.context.id}")
        if isinstance(user, str):
            return user
        return _json({key: user.get(key) for key in ("firstName", "lastName", "dateOfBirth", "minor", "language",
                                                     "createdAt")})

    @tool
    async def find_my_appointments(runtime: ToolRuntime[User], from_date: date | None = None,
                                   to_date: date | None = None, status: AppointmentStatus | None = None,
                                   specialization: str | None = None, limit: int = 20) -> str:
        """The user's own appointments, latest first: past visits (their medical history) and upcoming ones.

        Args:
            from_date: Only appointments on or after this day.
            to_date: Only appointments before this day.
            status: COMPLETED for past visits, BOOKED for upcoming ones; leave out for all.
            specialization: Only appointments whose specialization contains this text, such as "cardio".
            limit: How many, 1 to 50.
        """
        page = await get(runtime, f"{settings.appointment_service_url}/api/v1/appointments", {
            "patientId": runtime.context.id,
            "from": _instant(from_date), "to": _instant(to_date),
            "status": status, "specialization": specialization,
            "sort": "startTime,desc", "size": max(1, min(limit, 50)),
        })
        if isinstance(page, str):
            return page
        appointments = [{key: item.get(key) for key in (
            "id", "doctorName", "specializationName", "clinicName", "startTime", "endTime", "status", "notes",
            "recommendation")} for item in page.get("items", [])]
        return _json(appointments) if appointments else "The user has no appointments that match."

    @tool
    async def get_visit_medical_record(runtime: ToolRuntime[User], appointment_id: str) -> str:
        """What the doctor wrote at one visit: the recommendation, its plain-language explanation and the attached
        documents. Find the appointment's id with find_my_appointments first.

        Args:
            appointment_id: The id of one of the user's appointments.
        """
        try:
            appointment_id = str(uuid.UUID(appointment_id))
        except ValueError:
            return "That is not an appointment id; find it with find_my_appointments."
        record = await get(runtime, f"{settings.medical_record_service_url}/api/v1/appointments/{appointment_id}"
                                    "/medical-record")
        if isinstance(record, str):
            return "The doctor has not written anything for this visit yet." if record == "Nothing was found." \
                else record
        return _json({
            "doctorRecommendation": record.get("recommendation"),
            "explanation": record.get("aiRecommendation"),
            "documents": [{"fileName": d.get("fileName"), "createdAt": d.get("createdAt")}
                          for d in record.get("documents") or []],
            "updatedAt": record.get("updatedAt"),
        })

    @tool
    async def find_my_documents(runtime: ToolRuntime[User]) -> str:
        """Documents the user uploaded, such as blood tests, newest first, with what their analysis found."""
        documents = await get(runtime, f"{settings.medical_record_service_url}/api/v1/documents")
        if isinstance(documents, str):
            return documents
        if not documents:
            return "The user has not uploaded any documents."
        return _json([{
            "title": d.get("title"),
            "createdAt": d.get("createdAt"),
            "appointmentId": d.get("appointmentId"),
            "analysisStatus": d.get("analysisStatus"),
            "analysis": _analysis(d.get("analysis")),
        } for d in documents[:20]])

    return [get_my_profile, find_my_appointments, get_visit_medical_record, find_my_documents]


def _analysis(analysis: dict | None) -> dict | None:
    if not analysis:
        return None
    return {key: analysis.get(key) for key in ("documentType", "documentDate", "summary", "findings")}


def _instant(day: date | None) -> str | None:
    return None if day is None else datetime.combine(day, time(), UTC).isoformat().replace("+00:00", "Z")


def _json(value) -> str:
    return json.dumps(value, ensure_ascii=False)
