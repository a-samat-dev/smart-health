"""The HTTP API: POST /api/v1/analyses with a document's pages, for sh-medical-record-service only."""

import logging
import time

from fastapi import FastAPI, File, HTTPException, UploadFile, status
from openai import OpenAIError

from sh_document_analyzer.config import Settings
from sh_document_analyzer.document_analyzer import (AnalysisFailedError, AnalyzerNotConfiguredError,
                                                    DocumentAnalyzer, Page)
from sh_document_analyzer.files import content_type
from sh_document_analyzer.models import ApiError, DocumentAnalysis

log = logging.getLogger(__name__)


def create_app(settings: Settings, analyzer: DocumentAnalyzer | None = None) -> FastAPI:
    analyzer = analyzer or DocumentAnalyzer(settings)
    app = FastAPI(
        title="sh-document-analyzer",
        version="v1",
        description="Reads the documents patients upload, page by page, with AI. Reached only by "
                    "sh-medical-record-service inside the cluster, not through the gateway.",
    )
    log.info("Document analyzer ready: model %s, OpenAI timeout %ss, up to %d pages of %d bytes, OpenAI key %s",
             settings.openai_model, settings.openai_timeout_seconds, settings.max_pages, settings.max_file_bytes,
             "set" if settings.openai_api_key else "MISSING")

    @app.get("/health", tags=["Health"])
    async def health() -> dict:
        return {"status": "UP"}

    @app.post(
        "/api/v1/analyses",
        tags=["Analyses"],
        summary="Analyze a document",
        description=f"Its pages, in order, as 'files' parts: 1 to {settings.max_pages} PDFs, JPEGs or PNGs of at "
                    f"most {settings.max_file_bytes // (1024 * 1024)} MB each. Nothing is stored; the analysis is "
                    "returned.",
        response_model=DocumentAnalysis,
        responses={
            400: {"model": ApiError, "description": "No pages, too many, too large, or not a PDF, JPEG or PNG"},
            422: {"model": ApiError, "description": "The AI could not analyze the document"},
            502: {"model": ApiError, "description": "OpenAI failed or could not be reached"},
            503: {"model": ApiError, "description": "OPENAI_API_KEY is not set"},
        },
    )
    async def analyze(files: list[UploadFile] = File(...)) -> DocumentAnalysis:
        started = time.monotonic()
        pages = await _read_pages(files, settings)
        log.info("Analyzing a document of %d pages, %d bytes, types %s", len(pages),
                 sum(len(page.content) for page in pages), [page.content_type for page in pages])
        try:
            analysis = await analyzer.analyze(pages)
        except AnalyzerNotConfiguredError as e:
            raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, str(e)) from e
        except AnalysisFailedError as e:
            log.warning("Document of %d pages not analyzed after %d ms: %s", len(pages), _elapsed_ms(started), e)
            raise HTTPException(status.HTTP_422_UNPROCESSABLE_CONTENT, str(e)) from e
        except OpenAIError as e:
            log.warning("OpenAI failed to analyze a document of %d pages after %d ms: %s: %s", len(pages),
                        _elapsed_ms(started), type(e).__name__, e)
            raise HTTPException(status.HTTP_502_BAD_GATEWAY, "The AI service failed, please try again") from e
        log.info("Analyzed a document of %d pages in %d ms", len(pages), _elapsed_ms(started))
        return analysis

    return app


async def _read_pages(files: list[UploadFile], settings: Settings) -> list[Page]:
    if not files:
        log.warning("Rejected a document without pages")
        raise HTTPException(status.HTTP_400_BAD_REQUEST, "Send at least one page")
    if len(files) > settings.max_pages:
        log.warning("Rejected a document of %d pages, more than %d", len(files), settings.max_pages)
        raise HTTPException(status.HTTP_400_BAD_REQUEST, f"A document can have at most {settings.max_pages} pages")
    pages = []
    for number, file in enumerate(files, 1):
        content = await file.read(settings.max_file_bytes + 1)
        if len(content) > settings.max_file_bytes:
            log.warning("Rejected page %d of %d: larger than %d bytes", number, len(files), settings.max_file_bytes)
            raise HTTPException(status.HTTP_400_BAD_REQUEST,
                                f"Each page must be at most {settings.max_file_bytes // (1024 * 1024)} MB")
        kind = content_type(content)
        if kind is None:
            log.warning("Rejected page %d of %d: declared %s, but its %d bytes are not a PDF, JPEG or PNG", number,
                        len(files), file.content_type, len(content))
            raise HTTPException(status.HTTP_400_BAD_REQUEST, "Each page must be a PDF, JPEG or PNG")
        pages.append(Page(file.filename or "page", kind, content))
    return pages


def _elapsed_ms(started: float) -> int:
    return round((time.monotonic() - started) * 1000)
