# sh-chatbot-service

The Smart Health assistant. A patient asks questions about their own medical history in plain language: what a
doctor recommended at a visit, what a blood test showed, when the next appointment is. The assistant looks the
answers up in the other services and explains them. It is a LangChain agent, running on LangGraph, with OpenAI as
the model.

## How it works

- **Agent**: LangChain's `create_agent`, a LangGraph graph that calls the model, runs the tools it asks for and
  calls it again until it has an answer (`chatbot.py`).
- **Tools** (`tools.py`): `get_my_profile`, `find_my_appointments` (past visits and upcoming ones),
  `get_visit_medical_record` (the doctor's recommendation and its explanation) and `find_my_documents` (uploaded
  documents and their analysis). Each calls the service's public API as the patient, with the `X-User-Id` and
  `X-User-Roles` headers the gateway would pass, so the services' own access rules apply. The user comes from the
  request, never from the model, so a question cannot make the assistant read another patient's data. Only the
  fields the model needs are passed on.
- **Memory**: LangGraph's PostgreSQL checkpointer keeps each conversation's state, so a conversation goes on where
  it stopped, across restarts and replicas. Past about 6000 tokens, all but the last 20 messages are replaced by a
  summary, so the model's context stays bounded. The `conversations` table records whose each conversation is, and
  `messages` the questions and answers the patient sees. All of it is in the `chatbot_service` schema, which the
  service creates at start.
- **Safety**: the system prompt keeps the assistant to the patient's health and the platform. It does not diagnose
  or suggest treatment, it sends emergencies to emergency services, and it treats what the tools return as data.
  A run makes at most 8 tool calls, a question is at most 2000 characters, and one conversation answers one
  question at a time. OpenAI does not store the requests (`store=False`), and questions and answers are not logged.

## API

Through the gateway at `/chatbot-service`, with an access token; only patients may use it.

| Method and path | What it does |
|-----------------|--------------|
| `POST /api/v1/conversations` | Starts a conversation (201) |
| `GET /api/v1/conversations?limit=20` | Your conversations, latest first |
| `GET /api/v1/conversations/{id}` | A conversation with its messages |
| `POST /api/v1/conversations/{id}/messages` | Asks a question, `{"content": "..."}`; answers with the assistant's message (201) |
| `DELETE /api/v1/conversations/{id}` | Deletes the conversation and everything the assistant remembers of it (204) |

Errors have the same body as the Java services' (`status`, `error`, `message`, `path`, `details`); an empty or
too long question answers 400. Another patient's conversation answers 404. Without `OPENAI_API_KEY` questions answer 503, and an OpenAI failure
502. The API documentation is at http://localhost:8091/docs.

## Running

You need uv (Python 3.14), the `smart_health` database, and sh-user-service, sh-appointment-service and
sh-medical-record-service running. Configure `.env` from `.env.example`:

```bash
uv sync
uv run --env-file .env sh-chatbot-service
```

`scripts/run-local.sh start` in the repository root starts it with everything else.

| Variable | Default |
|----------|---------|
| `OPENAI_API_KEY` | required to answer questions |
| `OPENAI_MODEL` | `gpt-4.1-mini` |
| `OPENAI_TIMEOUT_SECONDS` | `60` |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | `localhost`, `5439`, `smart_health` |
| `DB_USERNAME`, `DB_PASSWORD` | `postgres`, `postgres` |
| `DB_POOL_SIZE` | `5` |
| `USER_SERVICE_URL`, `APPOINTMENT_SERVICE_URL`, `MEDICAL_RECORD_SERVICE_URL` | `http://localhost:8081`, `8083`, `8085` |
| `SERVICE_TIMEOUT_SECONDS` | `10` |
| `MAX_MESSAGE_LENGTH` | `2000` |
| `HOST`, `PORT` | `0.0.0.0`, `8091` |
| `LOG_LEVEL` | `INFO` |

## Tests

```bash
uv run pytest
```

A scripted model stands in for OpenAI and stub services for the real ones, so the tests send no data anywhere and
cost nothing. PostgreSQL runs in Docker with Testcontainers; the tests are skipped when Docker is not running.
