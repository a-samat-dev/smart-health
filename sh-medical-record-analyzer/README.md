# sh-medical-record-analyzer

Python RabbitMQ worker that uses OpenAI to explain the doctor's recommendation after the patient consents.
There is no HTTP API and no mock analysis. Only recommendation text, the current time and the patient's time zone
are sent to OpenAI; patient identifiers and attached documents are not sent. The model uses `temperature=0`,
structured output, a 60-second timeout and SDK retries.

## Result

The model returns exactly this shape:

```json
{
  "recommendation": "A clear explanation of the doctor's instructions.",
  "notifications": [
    {"datetime": "2026-11-14T20:00:00+05:00", "text": "Time for the evening walk your doctor recommended."}
  ]
}
```

`recommendation` is at most 4000 characters, so it fits `medical_records.ai_recommendation VARCHAR(4000)` and
also stays below the requested 4000-word maximum. Input is limited to 4000 words (the medical-record API already
limits the doctor's text to 4000 characters). Reminders must come from actionable instructions in the doctor's
text; without them `notifications` is empty. The prompt forbids invented medicines, doses, frequencies and
durations. Ambiguous medicine instructions should be clarified with the doctor rather than scheduled.

Reminders need an explicit UTC offset. The worker rejects past times, blank text, more than 1000 reminders and
times beyond the configured horizon, and deduplicates and sorts valid reminders. The default horizon is seven
future days, even for open-ended instructions; an earlier treatment end date must be respected.

## Messages

All use the durable `medical-records` topic exchange and JSON.

- Reads `medical-record.analysis-requested` from its own durable queue
  `medical-record-analyzer.medical-record-analysis-requested`. The flat record contains `id`, `appointmentId`,
  `doctorId`, `clientId`, `recommendation`, `documents`, `createdAt`, `updatedAt`, plus `requestId`, `requestedAt`
  and `timeZone` (IANA, such as `Asia/Almaty`). The service loads this record from its database when consent arrives.
- Publishes `medical-record.analyzed`: the result above plus `requestId`, `medicalRecordId`, `appointmentId`,
  `doctorId`, `clientId`, `recordUpdatedAt`, `requestedAt`, `timeZone` and `analyzedAt`. Medical-record-service saves the AI
  recommendation; notification-service stores the reminders and sends due pushes every minute.

A message is acknowledged only after RabbitMQ confirms its result. Failed analysis or publishing is retried with
exponential backoff (four attempts by default), then rejected to
`medical-record-analyzer.medical-record-analysis-requested.dlq`. Malformed requests go there at once. A publish
retry reuses the completed analysis instead of calling OpenAI again. A refusal or invalid model output is never
replaced with fabricated advice. The RabbitMQ connection is restored automatically after disconnects.

Start medical-record-service and notification-service once before sending work, so their result queues exist.
After fixing a failed request's cause, move it from the `.dlq` back to the original queue through RabbitMQ's
management UI at `http://localhost:15672`. Old mock result messages use the previous contract and are rejected by
the updated Java consumers; deploy the three services together and request a fresh analysis.

## Running

You need uv (Python 3.14), RabbitMQ and an OpenAI API key. Configure the analyzer's `.env` from `.env.example`:

```dotenv
OPENAI_API_KEY=your-key
OPENAI_MODEL=gpt-4.1-mini
REMINDER_HORIZON_DAYS=7
```

```bash
uv sync
uv run --env-file .env sh-medical-record-analyzer
```

`python -m sh_medical_record_analyzer` is supported too.

| Variable | Default |
|----------|---------|
| `OPENAI_API_KEY` | required; missing keys cause analysis to fail rather than returning mock data |
| `OPENAI_MODEL` | `gpt-4.1-mini`; use a model supporting structured Chat Completions and temperature 0 |
| `REMINDER_HORIZON_DAYS` | `7`, bounded to 1–30 |
| `RABBITMQ_URL` | `amqp://guest:guest@localhost:5672/` |
| `PREFETCH_COUNT` | `10` |
| `RETRY_MAX_ATTEMPTS` | `4` |
| `RETRY_INITIAL_DELAY_SECONDS`, `RETRY_MULTIPLIER`, `RETRY_MAX_DELAY_SECONDS` | `1`, `2`, `10` |
| `LOG_LEVEL` | `INFO` |

## Tests

```bash
uv run pytest
```

Tests fake OpenAI and RabbitMQ; they do not send medical data externally or incur API charges.
