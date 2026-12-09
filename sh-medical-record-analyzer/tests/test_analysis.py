import json
from dataclasses import replace
from datetime import UTC, datetime, timedelta
from types import SimpleNamespace
from unittest.mock import AsyncMock

import pytest
import httpx
from langchain_core.messages import AIMessage
from pydantic import ValidationError

from sh_medical_record_analyzer.incoming_messages import MedicalRecord
from sh_medical_record_analyzer.medical_record_analyzer import (AnalysisContent, MedicalRecordAnalyzer, Reminder,
                                                               chat_model)
from test_messages import RECORD
from test_worker import SETTINGS

KEYED = replace(SETTINGS, openai_api_key="test-key")


class FakeModel:
    """A stand-in for the LangChain chat model, so tests send no medical data out and cost nothing."""

    def __init__(self, content=None):
        self.ainvoke = AsyncMock(return_value={"raw": AIMessage(content=""), "parsed": content, "parsing_error": None})
        self.structured_with = None

    def with_structured_output(self, schema, **options):
        self.structured_with = (schema, options)
        return SimpleNamespace(ainvoke=self.ainvoke)


def analyzer_with(content=None):
    model = FakeModel(content)
    return MedicalRecordAnalyzer(SETTINGS, model), model


def test_uses_a_deterministic_model_that_openai_does_not_store():
    model = chat_model(KEYED)

    assert model.temperature == 0
    assert model.model_name == SETTINGS.openai_model
    assert model.store is False


async def test_asks_for_the_structured_analysis_without_the_patients_identity():
    analyzer, model = analyzer_with(AnalysisContent(recommendation="Rest as prescribed.", notifications=[]))
    record = MedicalRecord.from_dict(RECORD)

    result = await analyzer.analyze(record)

    assert model.structured_with == (AnalysisContent, {"method": "json_schema", "include_raw": True})
    messages = model.ainvoke.call_args.args[0]
    content = json.loads(messages[1]["content"])
    assert content["recommendation"] == RECORD["recommendation"]
    assert content["timeZone"] == "Asia/Almaty"
    assert "clientId" not in content
    sent = json.loads(result.to_json())
    assert sent["recommendation"] == "Rest as prescribed."
    assert sent["notifications"] == []
    assert sent["requestId"] == RECORD["requestId"]
    assert sent["timeZone"] == "Asia/Almaty"


async def test_preserves_explicit_reminders_with_time_zones_and_removes_duplicates():
    when = datetime.now(UTC) + timedelta(hours=1)
    reminder = Reminder(datetime=when, text="Take the prescribed medicine with breakfast.")
    analyzer, _ = analyzer_with(AnalysisContent(recommendation="Follow the doctor's instructions.",
                                                notifications=[reminder, reminder]))
    result = await analyzer.analyze(MedicalRecord.from_dict(RECORD))
    assert result.result.notifications == [reminder]
    assert result.result.notifications[0].datetime.tzinfo is not None


@pytest.mark.parametrize("days", [-1, 31])
async def test_rejects_past_or_unbounded_model_reminders(days):
    analyzer, _ = analyzer_with(AnalysisContent(recommendation="Rest.", notifications=[
        Reminder(datetime=datetime.now(UTC) + timedelta(days=days), text="Walk.")]))
    with pytest.raises(ValueError, match="allowed range"):
        await analyzer.analyze(MedicalRecord.from_dict(RECORD))


@pytest.mark.parametrize("text", ["", "x" * 4001])
def test_limits_ai_text_to_the_database_column(text):
    with pytest.raises(ValidationError):
        AnalysisContent(recommendation=text, notifications=[])


def test_rejects_reminders_without_a_time_zone():
    with pytest.raises(ValidationError):
        Reminder(datetime="2030-01-01T09:00:00", text="Walk.")


async def test_refused_or_missing_model_output_is_not_published_as_a_result():
    analyzer, _ = analyzer_with(None)
    with pytest.raises(ValueError, match="structured analysis"):
        await analyzer.analyze(MedicalRecord.from_dict(RECORD))


async def test_missing_key_does_not_fall_back_to_mock_medical_advice():
    analyzer = MedicalRecordAnalyzer(replace(SETTINGS, openai_api_key=""))
    with pytest.raises(RuntimeError, match="OPENAI_API_KEY"):
        await analyzer.analyze(MedicalRecord.from_dict(RECORD))


async def test_langchain_sends_a_strict_schema_and_parses_the_model_response():
    """Exercise the SDK boundary without an external request or a paid completion."""
    def handle(request):
        body = json.loads(request.content)
        assert body["temperature"] == 0
        assert body["store"] is False
        assert body["response_format"]["type"] == "json_schema"
        assert body["response_format"]["json_schema"]["strict"] is True
        return httpx.Response(200, json={
            "id": "test-completion", "object": "chat.completion", "created": 0,
            "model": SETTINGS.openai_model,
            "choices": [{"index": 0, "finish_reason": "stop", "message": {
                "role": "assistant",
                "content": json.dumps({"recommendation": "Rest as the doctor advised.", "notifications": []}),
            }}],
        })

    async with httpx.AsyncClient(transport=httpx.MockTransport(handle)) as http_client:
        model = chat_model(KEYED, http_async_client=http_client)
        result = await MedicalRecordAnalyzer(SETTINGS, model).analyze(MedicalRecord.from_dict(RECORD))
    assert result.result.recommendation == "Rest as the doctor advised."
    assert result.result.notifications == []
