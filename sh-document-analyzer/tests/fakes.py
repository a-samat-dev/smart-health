from types import SimpleNamespace
from unittest.mock import AsyncMock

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


def openai_returning(content=None, refusal=None, error=None):
    """A stand-in for AsyncOpenAI, so tests send no medical data out and cost nothing."""
    if error is not None:
        parse = AsyncMock(side_effect=error)
    else:
        message = SimpleNamespace(parsed=content, refusal=refusal)
        parse = AsyncMock(return_value=SimpleNamespace(choices=[SimpleNamespace(message=message)]))
    return SimpleNamespace(chat=SimpleNamespace(completions=SimpleNamespace(parse=parse))), parse
