import base64

import pytest

from fakes import CONTENT, PDF, PNG, SETTINGS, openai_returning
from sh_document_analyzer.config import Settings
from sh_document_analyzer.document_analyzer import (AnalysisFailedError, AnalyzerNotConfiguredError,
                                                    DocumentAnalyzer, Page)
from sh_document_analyzer.models import DocumentContent


async def test_sends_every_page_in_order_with_temperature_zero_and_a_structured_format():
    client, parse = openai_returning(CONTENT)
    analyzer = DocumentAnalyzer(SETTINGS, client)

    analysis = await analyzer.analyze([Page("blood test of Dana.pdf", "application/pdf", PDF),
                                       Page("scan.png", "image/png", PNG)])

    options = parse.call_args.kwargs
    assert options["temperature"] == 0
    assert options["model"] == "test-model"
    assert options["store"] is False
    assert options["response_format"] is DocumentContent
    parts = options["messages"][1]["content"]
    assert parts[0] == {"type": "file", "file": {
        "filename": "page-1.pdf", "file_data": "data:application/pdf;base64," + base64.b64encode(PDF).decode()}}
    assert parts[1]["type"] == "image_url"
    assert parts[1]["image_url"]["url"] == "data:image/png;base64," + base64.b64encode(PNG).decode()
    # The patient's own file names are not sent.
    assert "Dana" not in str(options["messages"])
    assert analysis.page_count == 2
    assert analysis.model == "test-model"
    assert analysis.findings[0].flag == "LOW"


async def test_a_refusal_is_not_turned_into_an_analysis():
    client, _ = openai_returning(refusal="I cannot help with that")
    with pytest.raises(AnalysisFailedError):
        await DocumentAnalyzer(SETTINGS, client).analyze([Page("a.pdf", "application/pdf", PDF)])


async def test_needs_an_api_key():
    with pytest.raises(AnalyzerNotConfiguredError):
        await DocumentAnalyzer(Settings(openai_api_key="")).analyze([Page("a.pdf", "application/pdf", PDF)])


@pytest.mark.parametrize("written, stored", [("2026-11-02", "2026-11-02"), ("02.11.2026", None), (None, None)])
def test_keeps_only_exact_iso_dates(written, stored):
    assert DocumentContent.model_validate({**CONTENT.model_dump(), "document_date": written}).document_date == stored
