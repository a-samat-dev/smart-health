from dataclasses import replace

import httpx
from fastapi.testclient import TestClient
from langchain_core.messages import AIMessage, HumanMessage, ToolMessage

from conftest import DOCTOR, OTHER_PATIENT, PATIENT, VISIT_ID, calls
from sh_chatbot_service.api import create_app
from sh_chatbot_service.config import Settings
from sh_chatbot_service.tools import build_tools


def new_conversation(client) -> str:
    response = client.post("/api/v1/conversations", headers=PATIENT)
    assert response.status_code == 201
    return response.json()["id"]


def ask(client, conversation_id, content, headers=PATIENT):
    return client.post(f"/api/v1/conversations/{conversation_id}/messages", json={"content": content},
                       headers=headers)


def test_answers_from_the_patients_own_appointments_and_records(start, services):
    client, model = start(calls("find_my_appointments", status="COMPLETED"),
                          calls("get_visit_medical_record", appointment_id=VISIT_ID),
                          AIMessage(content="On 2 November your cardiologist advised daily 30-minute walks."))
    conversation_id = new_conversation(client)

    response = ask(client, conversation_id, "What did my cardiologist recommend?")

    assert response.status_code == 201
    assert response.json()["role"] == "assistant"
    assert response.json()["content"] == "On 2 November your cardiologist advised daily 30-minute walks."
    # Every call is made as the patient, and only for the patient's own appointments.
    assert {request.headers["X-User-Id"] for request in services.requests} == {PATIENT["X-User-Id"]}
    appointments = services.requests[0]
    assert appointments.url.params["patientId"] == PATIENT["X-User-Id"]
    assert appointments.url.params["status"] == "COMPLETED"
    # The model got the record, without fields it does not need, such as the patient's name.
    tool_results = [m.content for m in model.received[-1] if isinstance(m, ToolMessage)]
    assert "Walk 30 minutes a day." in tool_results[1]
    assert "Dana Omarova" not in tool_results[0]

    details = client.get(f"/api/v1/conversations/{conversation_id}", headers=PATIENT).json()
    assert details["title"] == "What did my cardiologist recommend?"
    assert [(m["role"], m["content"]) for m in details["messages"]] == [
        ("user", "What did my cardiologist recommend?"),
        ("assistant", "On 2 November your cardiologist advised daily 30-minute walks.")]


def test_remembers_the_conversation_after_a_restart(start):
    client, _ = start(AIMessage(content="Hello Dana."))
    conversation_id = new_conversation(client)
    ask(client, conversation_id, "My name is Dana.")

    # Another app on the same database, as after a restart or on another replica.
    restarted, model = start(AIMessage(content="Your name is Dana."))
    response = ask(restarted, conversation_id, "What is my name?")

    assert response.json()["content"] == "Your name is Dana."
    sent = [m.content for m in model.received[0] if isinstance(m, HumanMessage)]
    assert sent == ["My name is Dana.", "What is my name?"]


def test_the_system_prompt_says_what_the_assistant_must_not_do_and_today(start):
    client, model = start(AIMessage(content="Hi."))
    ask(client, new_conversation(client), "Hi")

    prompt = model.received[0][0].content
    assert "do not diagnose" in prompt
    assert "emergency services" in prompt
    assert "Today is" in prompt


def test_the_model_cannot_choose_whose_data_to_read():
    # The user comes from the run's context; no tool takes a user or patient id from the model.
    for tool in build_tools(Settings(), httpx.AsyncClient()):
        assert not {"user_id", "patient_id", "runtime"} & set(tool.args)


def test_tells_the_model_when_a_service_fails(start, services):
    services.status = 503
    client, model = start(calls("find_my_appointments"), AIMessage(content="Please try again later."))

    response = ask(client, new_conversation(client), "When is my next visit?")

    assert response.status_code == 201
    [tool_result] = [m.content for m in model.received[-1] if isinstance(m, ToolMessage)]
    assert "try again" in tool_result


def test_another_patient_cannot_read_or_use_a_conversation(start):
    client, _ = start()
    conversation_id = new_conversation(client)

    assert client.get(f"/api/v1/conversations/{conversation_id}", headers=OTHER_PATIENT).status_code == 404
    assert ask(client, conversation_id, "Hi", headers=OTHER_PATIENT).status_code == 404
    assert client.delete(f"/api/v1/conversations/{conversation_id}", headers=OTHER_PATIENT).status_code == 404
    assert conversation_id not in [c["id"] for c in client.get("/api/v1/conversations",
                                                               headers=OTHER_PATIENT).json()]


def test_only_signed_in_patients_can_talk_to_the_assistant(start):
    client, _ = start()

    assert client.post("/api/v1/conversations").status_code == 401
    refused = client.post("/api/v1/conversations", headers=DOCTOR).json()
    assert (refused["status"], refused["error"], refused["message"], refused["path"]) == (
        403, "Forbidden", "Only patients can talk to the assistant", "/api/v1/conversations")


def test_lists_the_patients_conversations_latest_first(start):
    client, _ = start(AIMessage(content="Answer."))
    first = new_conversation(client)
    second = new_conversation(client)
    ask(client, first, "A question")

    listed = [c["id"] for c in client.get("/api/v1/conversations", headers=PATIENT).json()]

    assert listed.index(first) < listed.index(second)


def test_deleting_a_conversation_forgets_it(start):
    client, _ = start(AIMessage(content="Noted."), AIMessage(content="I do not know your name."))
    conversation_id = new_conversation(client)
    ask(client, conversation_id, "My name is Dana.")

    assert client.delete(f"/api/v1/conversations/{conversation_id}", headers=PATIENT).status_code == 204

    assert client.get(f"/api/v1/conversations/{conversation_id}", headers=PATIENT).status_code == 404
    assert ask(client, conversation_id, "What is my name?").status_code == 404


def test_refuses_empty_and_too_long_questions(start):
    client, _ = start()
    conversation_id = new_conversation(client)

    empty = ask(client, conversation_id, "")
    assert empty.status_code == 400
    assert empty.json()["message"] == "The request is not valid"
    assert empty.json()["details"][0].startswith("content: ")
    assert ask(client, conversation_id, "x" * 201).status_code == 400


def test_answers_503_without_an_openai_key(database, services):
    app = create_app(replace(database, openai_api_key=""), None, httpx.MockTransport(services.handle))
    with TestClient(app) as client:
        response = ask(client, new_conversation(client), "Hi")

    assert response.status_code == 503
