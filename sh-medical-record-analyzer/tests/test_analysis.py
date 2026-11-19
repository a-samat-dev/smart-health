import json
from dataclasses import replace
from datetime import UTC, datetime, timedelta
from types import SimpleNamespace
from unittest.mock import AsyncMock

import pytest
import httpx
from openai import AsyncOpenAI
from pydantic import ValidationError

from sh_medical_record_analyzer.incoming_messages import MedicalRecord
from sh_medical_record_analyzer.medical_record_analyzer import AnalysisContent, MedicalRecordAnalyzer, Reminder
from test_messages import RECORD
from test_worker import SETTINGS


def analyzer_with(content=None, refusal=None):
    message = SimpleNamespace(parsed=content, refusal=refusal)
    parse = AsyncMock(return_value=SimpleNamespace(choices=[SimpleNamespace(message=message)]))
    client = SimpleNamespace(chat=SimpleNamespace(completions=SimpleNamespace(parse=parse)))
    return MedicalRecordAnalyzer(SETTINGS, client), parse


async def test_calls_openai_with_temperature_zero_and_the_required_structured_format():
    analyzer, parse = analyzer_with(AnalysisContent(recommendation="Rest as prescribed.", notifications=[]))
    record = MedicalRecord.from_dict(RECORD)

    result = await analyzer.analyze(record)

    options = parse.call_args.kwargs
    assert options["temperature"] == 0
    assert options["model"] == SETTINGS.openai_model
    assert options["response_format"] is AnalysisContent
    assert options["store"] is False
    content = json.loads(options["messages"][1]["content"])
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
    analyzer, _ = analyzer_with(refusal="Cannot analyze")
    with pytest.raises(ValueError, match="structured analysis"):
        await analyzer.analyze(MedicalRecord.from_dict(RECORD))


async def test_missing_key_does_not_fall_back_to_mock_medical_advice():
    analyzer = MedicalRecordAnalyzer(replace(SETTINGS, openai_api_key=""))
    with pytest.raises(RuntimeError, match="OPENAI_API_KEY"):
        await analyzer.analyze(MedicalRecord.from_dict(RECORD))


async def test_real_sdk_serializes_the_schema_and_parses_the_model_response():
    """Exercise the SDK boundary without an external request or a paid completion."""
    def handle(request):
        body = json.loads(request.content)
        assert body["temperature"] == 0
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

    async with AsyncOpenAI(api_key="test-key", http_client=httpx.AsyncClient(
            transport=httpx.MockTransport(handle))) as client:
        result = await MedicalRecordAnalyzer(SETTINGS, client).analyze(MedicalRecord.from_dict(RECORD))
    assert result.result.recommendation == "Rest as the doctor advised."
    assert result.result.notifications == []
