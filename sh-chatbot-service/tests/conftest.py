"""PostgreSQL in Docker for the conversations and the agent's memory, a scripted model in place of OpenAI, and stub
services in place of the real ones, so the tests send no data anywhere and cost nothing."""

import json
import httpx
import pytest
from fastapi.testclient import TestClient
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage, BaseMessage
from langchain_core.outputs import ChatGeneration, ChatResult
from pydantic import Field

from sh_chatbot_service.api import create_app
from sh_chatbot_service.config import Settings

PATIENT = {"X-User-Id": "11111111-1111-1111-1111-111111111111", "X-User-Roles": "PATIENT"}
OTHER_PATIENT = {"X-User-Id": "22222222-2222-2222-2222-222222222222", "X-User-Roles": "PATIENT"}
DOCTOR = {"X-User-Id": "33333333-3333-3333-3333-333333333333", "X-User-Roles": "DOCTOR"}
VISIT_ID = "44444444-4444-4444-4444-444444444444"


class ScriptedModel(BaseChatModel):
    """Answers with the given messages in turn, and keeps what it was sent."""

    responses: list[AIMessage]
    received: list[list[BaseMessage]] = Field(default_factory=list)

    @property
    def _llm_type(self) -> str:
        return "scripted"

    def _generate(self, messages, stop=None, run_manager=None, **kwargs) -> ChatResult:
        self.received.append(list(messages))
        return ChatResult(generations=[ChatGeneration(message=self.responses.pop(0))])

    def bind_tools(self, tools, **kwargs):
        return self


def calls(tool: str, **args) -> AIMessage:
    return AIMessage(content="", tool_calls=[{"name": tool, "args": args, "id": f"call-{tool}"}])


class Services:
    """Stands in for sh-user-service, sh-appointment-service and sh-medical-record-service."""

    def __init__(self):
        self.requests: list[httpx.Request] = []
        self.status = 200

    def handle(self, request: httpx.Request) -> httpx.Response:
        self.requests.append(request)
        if self.status != 200:
            return httpx.Response(self.status, json={"detail": "failed"})
        path = request.url.path
        if path.startswith("/api/v1/users/"):
            body = {"id": PATIENT["X-User-Id"], "firstName": "Dana", "lastName": "Omarova", "email": "d@test.com",
                    "phoneNumber": "+77010000000", "dateOfBirth": "1990-05-01", "minor": False, "language": "EN",
                    "createdAt": "2026-01-01T00:00:00Z"}
        elif path == "/api/v1/appointments":
            body = {"items": [{"id": VISIT_ID, "doctorName": "Aigerim Nurlanova", "clientName": "Dana Omarova",
                               "specializationName": "Cardiologist", "clinicName": None,
                               "startTime": "2026-11-02T09:00:00Z", "endTime": "2026-11-02T09:30:00Z",
                               "status": "COMPLETED", "notes": "Chest pain", "recommendation": None}],
                    "nextCursor": None}
        elif path == f"/api/v1/appointments/{VISIT_ID}/medical-record":
            body = {"recommendation": "Walk 30 minutes a day.", "aiRecommendation": "Daily walks help the heart.",
                    "documents": [], "updatedAt": "2026-11-02T10:00:00Z"}
        elif path == "/api/v1/documents":
            body = []
        else:
            return httpx.Response(404)
        return httpx.Response(200, content=json.dumps(body))


@pytest.fixture(scope="session")
def database() -> Settings:
    try:
        import docker
        docker.from_env().ping()
    except Exception:
        pytest.skip("Docker is not running")
    from testcontainers.community.postgres import PostgresContainer
    with PostgresContainer("postgres:18-alpine", driver=None) as postgres:
        yield Settings(db_host=postgres.get_container_host_ip(), db_port=int(postgres.get_exposed_port(5432)),
                       db_name=postgres.dbname, db_username=postgres.username, db_password=postgres.password,
                       openai_api_key="test-key", max_message_length=200)


@pytest.fixture
def services() -> Services:
    return Services()


@pytest.fixture
def start(database, services):
    """A running app with the given scripted answers; call it again for another app on the same database."""
    clients = []

    def start_app(*responses: AIMessage, settings: Settings | None = None) -> tuple[TestClient, ScriptedModel]:
        model = ScriptedModel(responses=list(responses))
        app = create_app(settings or database, model, httpx.MockTransport(services.handle))
        client = TestClient(app)
        client.__enter__()
        clients.append(client)
        return client, model

    yield start_app
    for client in clients:
        client.__exit__(None, None, None)

