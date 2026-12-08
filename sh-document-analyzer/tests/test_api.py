import httpx
import pytest
from fastapi.testclient import TestClient
from openai import APIConnectionError

from fakes import CONTENT, JPEG, PDF, PNG, SETTINGS, openai_returning
from sh_document_analyzer.api import create_app
from sh_document_analyzer.document_analyzer import DocumentAnalyzer


def client_with(**openai):
    fake, parse = openai_returning(**openai)
    return TestClient(create_app(SETTINGS, DocumentAnalyzer(SETTINGS, fake))), parse


def post(client, *pages):
    return client.post("/api/v1/analyses", files=[("files", (name, content)) for name, content in pages])


def test_answers_with_the_analysis_in_camel_case():
    client, parse = client_with(content=CONTENT)

    response = post(client, ("p1.pdf", PDF), ("p2.png", PNG), ("p3.jpg", JPEG))

    assert response.status_code == 200
    body = response.json()
    assert body["documentType"] == "Blood test"
    assert body["documentDate"] == "2026-11-02"
    assert body["pageCount"] == 3
    assert body["findings"][0] == {"name": "Hemoglobin", "value": "110", "unit": "g/L",
                                   "referenceRange": "120-160", "flag": "LOW"}
    assert body["analyzedAt"]
    assert len(parse.call_args.kwargs["messages"][1]["content"]) == 3


@pytest.mark.parametrize("pages, message", [
    ([("notes.txt", b"hello")], "Each page must be a PDF, JPEG or PNG"),
    ([("big.pdf", PDF + b"x" * 100)], "Each page must be at most 0 MB"),
    ([("p.pdf", PDF)] * 4, "A document can have at most 3 pages"),
])
def test_refuses_pages_it_cannot_take(pages, message):
    client, parse = client_with(content=CONTENT)

    response = post(client, *pages)

    assert response.status_code == 400
    assert response.json()["detail"] == message
    parse.assert_not_called()


def test_requires_at_least_one_page():
    client, _ = client_with(content=CONTENT)
    assert client.post("/api/v1/analyses").status_code == 422


def test_a_refused_document_is_unprocessable():
    client, _ = client_with(refusal="No")
    assert post(client, ("p.pdf", PDF)).status_code == 422


def test_an_openai_failure_is_a_bad_gateway_so_the_caller_may_retry():
    client, _ = client_with(error=APIConnectionError(request=httpx.Request("POST", "https://api.openai.com")))
    assert post(client, ("p.pdf", PDF)).status_code == 502


def test_health():
    client, _ = client_with(content=CONTENT)
    assert client.get("/health").json() == {"status": "UP"}
