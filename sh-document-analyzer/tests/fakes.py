from types import SimpleNamespace
from unittest.mock import AsyncMock

from langchain_core.messages import AIMessage

from sh_document_analyzer.config import Settings
from sh_document_analyzer.models import DocumentContent, Finding

SETTINGS = Settings(openai_api_key="test-key", openai_model="test-model", max_pages=3, max_file_bytes=100)

PDF = b"%PDF-1.7 blood test"
PNG = b"\x89PNG\r\n\x1a\n\x00"
JPEG = b"\xff\xd8\xff\xe0 scan"

CONTENT = DocumentContent(
    document_type="Blood test",
    title="Complete blood count",
    document_date="2026-11-02",
    language="en",
    summary="Hemoglobin is below the reference range.",
    findings=[Finding(name="Hemoglobin", value="110", unit="g/L", reference_range="120-160", flag="LOW")],
)


class FakeModel:
    """A stand-in for the LangChain chat model, so tests send no medical data out and cost nothing."""

    def __init__(self, ainvoke: AsyncMock):
        self.ainvoke = ainvoke
        self.structured_with = None

    def with_structured_output(self, schema, **options):
        self.structured_with = (schema, options)
        return SimpleNamespace(ainvoke=self.ainvoke)


def openai_returning(content=None, refusal=None, error=None):
    """The fake model, and its ainvoke to check what was sent."""
    if error is not None:
        ainvoke = AsyncMock(side_effect=error)
    else:
        raw = AIMessage(content="", additional_kwargs={"refusal": refusal} if refusal else {})
        ainvoke = AsyncMock(return_value={"raw": raw, "parsed": content, "parsing_error": None})
    return FakeModel(ainvoke), ainvoke
