# sh-document-analyzer

FastAPI service that reads the documents patients upload, such as lab results or discharge summaries, page by
page with OpenAI, and returns a structured analysis. It stores nothing: sh-medical-record-service, which owns
the documents, calls it and saves the result as the document's metadata. Runs on port 8088, inside the cluster
only; the gateway does not route to it.

## API

| Method | Path               | What it does                                        | Success |
|--------|--------------------|-----------------------------------------------------|---------|
| POST   | `/api/v1/analyses` | Analyzes one document: its pages, in order, as multipart `files` parts | 200 |
| GET    | `/health`          | `{"status": "UP"}`                                  | 200     |

Swagger UI is at `/docs`, the OpenAPI document at `/openapi.json`.

A document has 1 to 20 pages (`MAX_PAGES`), each a PDF, JPEG or PNG of at most 10 MB (`MAX_FILE_MB`); the kind is
read from the file's first bytes. A PDF may hold several pages itself. The answer:

```json
{
  "documentType": "Blood test",
  "title": "Complete blood count",
  "documentDate": "2026-11-02",
  "language": "en",
  "summary": "A complete blood count. Hemoglobin is below the reference range; ask your doctor about it.",
  "findings": [
    {"name": "Hemoglobin", "value": "110", "unit": "g/L", "referenceRange": "120-160", "flag": "LOW"}
  ],
  "pageCount": 2,
  "model": "gpt-4.1-mini",
  "analyzedAt": "2026-12-06T10:00:00Z"
}
```

`documentDate` is `YYYY-MM-DD` or null when the document does not state it exactly. `flag` is `LOW`, `NORMAL`,
`HIGH`, `ABNORMAL` or null. `documentType`, `title` and `summary` are in the document's language.

| Status | When                                                                                 |
|--------|--------------------------------------------------------------------------------------|
| 400    | Too many pages, a page that is too large, or one that is not a PDF, JPEG or PNG      |
| 422    | No `files` part, or the AI refused the document or gave no usable answer; sending it again will not help |
| 502    | OpenAI failed or could not be reached; the caller may retry                          |
| 503    | `OPENAI_API_KEY` is not set                                                          |

## What is sent to OpenAI

The pages, labelled `page-1.pdf` and so on, not with the patient's own file names, and nothing else about the
patient or the visit. The model runs with `temperature=0`, structured output and `store=False`, so OpenAI does
not keep the documents. The prompt treats the document as data, forbids diagnoses, treatment advice and values the
document does not contain, and asks the model to say which parts were unreadable. The SDK retries failed calls
twice; each call times out after `OPENAI_TIMEOUT_SECONDS`.

## Running

You need uv (Python 3.14) and an OpenAI API key. Configure `.env` from `.env.example`:

```bash
uv sync
uv run --env-file .env sh-document-analyzer
```

`python -m sh_document_analyzer` works too.

| Variable                 | Default                                                       |
|--------------------------|---------------------------------------------------------------|
| `OPENAI_API_KEY`         | required; without it analyses answer 503                     |
| `OPENAI_MODEL`           | `gpt-4.1-mini`; it must read images and PDFs and support structured outputs |
| `OPENAI_TIMEOUT_SECONDS` | `90`; sh-medical-record-service waits 120 seconds in all      |
| `MAX_PAGES`              | `20`                                                          |
| `MAX_FILE_MB`            | `10`                                                          |
| `HOST`, `PORT`           | `0.0.0.0`, `8088`                                             |
| `LOG_LEVEL`              | `INFO`                                                        |

## Tests

```bash
uv run pytest
```

The tests stand in for OpenAI, so they send no medical data out and cost nothing.
