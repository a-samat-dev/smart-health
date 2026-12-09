import base64
import json

import httpx
import pytest

from fakes import CONTENT, PDF, PNG, SETTINGS, openai_returning
from sh_document_analyzer.config import Settings
from sh_document_analyzer.document_analyzer import (AnalysisFailedError, AnalyzerNotConfiguredError,
                                                    DocumentAnalyzer, Page, chat_model)
from sh_document_analyzer.models import DocumentContent


def test_uses_a_deterministic_model_that_openai_does_not_store():
    model = chat_model(SETTINGS)

    assert model.temperature == 0
    assert model.model_name == "test-model"
    assert model.store is False


async def test_sends_every_page_in_order_and_asks_for_a_structured_format():
    model, ainvoke = openai_returning(CONTENT)
    analyzer = DocumentAnalyzer(SETTINGS, model)

    analysis = await analyzer.analyze([Page("blood test of Dana.pdf", "application/pdf", PDF),
                                       Page("scan.png", "image/png", PNG)])

    assert model.structured_with == (DocumentContent, {"method": "json_schema", "include_raw": True})
    messages = ainvoke.call_args.args[0]
    parts = messages[1]["content"]
    assert parts[0] == {"type": "file", "file": {
        "filename": "page-1.pdf", "file_data": "data:application/pdf;base64," + base64.b64encode(PDF).decode()}}
    assert parts[1]["type"] == "image_url"
    assert parts[1]["image_url"]["url"] == "data:image/png;base64," + base64.b64encode(PNG).decode()
    # The patient's own file names are not sent.
    assert "Dana" not in str(messages)
    assert analysis.page_count == 2
    assert analysis.model == "test-model"
    assert analysis.findings[0].flag == "LOW"


async def test_a_refusal_is_not_turned_into_an_analysis():
    model, _ = openai_returning(refusal="I cannot help with that")
    with pytest.raises(AnalysisFailedError):
        await DocumentAnalyzer(SETTINGS, model).analyze([Page("a.pdf", "application/pdf", PDF)])


async def test_langchain_sends_the_pages_as_openai_files_and_images_with_a_strict_schema():
    sent = {}

    def handle(request):
        sent.update(json.loads(request.content))
        return httpx.Response(200, json={
            "id": "test", "object": "chat.completion", "created": 0, "model": "test-model",
            "choices": [{"index": 0, "finish_reason": "stop", "message": {
                "role": "assistant", "content": CONTENT.model_dump_json(by_alias=False)}}],
        })

    async with httpx.AsyncClient(transport=httpx.MockTransport(handle)) as http_client:
        model = chat_model(SETTINGS, http_async_client=http_client)
        analysis = await DocumentAnalyzer(SETTINGS, model).analyze([Page("a.pdf", "application/pdf", PDF),
                                                                     Page("b.png", "image/png", PNG)])

    assert sent["store"] is False
    assert sent["response_format"]["json_schema"]["strict"] is True
    parts = sent["messages"][1]["content"]
    assert parts[0]["file"]["filename"] == "page-1.pdf"
    assert parts[1]["image_url"]["detail"] == "high"
    assert analysis.findings[0].name == "Hemoglobin"


async def test_needs_an_api_key():
    with pytest.raises(AnalyzerNotConfiguredError):
        await DocumentAnalyzer(Settings(openai_api_key="")).analyze([Page("a.pdf", "application/pdf", PDF)])


@pytest.mark.parametrize("written, stored", [("2026-11-02", "2026-11-02"), ("02.11.2026", None), (None, None)])
def test_keeps_only_exact_iso_dates(written, stored):
    assert DocumentContent.model_validate({**CONTENT.model_dump(), "document_date": written}).document_date == stored
