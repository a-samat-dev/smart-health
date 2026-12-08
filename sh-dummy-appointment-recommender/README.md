# sh-dummy-appointment-recommender

Python job that writes a recommendation for the patient onto each appointment that started in the last hour and is
still `BOOKED`. OpenAI writes the recommendation from the doctor's specialization and the patient's notes. The
job then announces it on RabbitMQ. There is no HTTP API and no mock output: without `OPENAI_API_KEY` it writes
nothing.

## Direct database access (temporary)

All the logic is in this service. It reads and writes sh-appointment-service's tables in the `appointment_service`
schema directly, rather than calling that service's API. This is a temporary shortcut that breaks the
one-schema-per-service rule.

- sh-appointment-service's Flyway migrations own the tables; this job never changes the schema.
- The job writes only `appointments.recommendation`, `recommended_at` and `updated_at`, and inserts
  `appointment_history` rows. sh-appointment-service never writes the recommendation columns, so neither
  overwrites the other.
- `tests/test_appointment_repository.py` runs the job's SQL on PostgreSQL with sh-appointment-service's
  migrations, so a schema change that breaks the job fails its tests.

## What a run does

The job runs at start, then every `RECOMMENDATION_INTERVAL_MINUTES` (15 by default):

1. It reads the appointments that started in the last `RECOMMENDATION_LOOKBACK_MINUTES` (60), are `BOOKED` and have
   no recommendation yet.
2. For each one, OpenAI writes a short recommendation. Only the specialization name and the patient's notes are
   sent; names, ids and times are not. The temperature is 1.0, so the advice varies from one patient to the
   next. The prompt asks for general self-care advice: no diagnoses, medicines, doses or tests, and urgent care for
   symptoms that sound like an emergency.
3. One SQL statement stores the recommendation and adds a `RECOMMENDATION_ADDED` row to the appointment's history,
   with no user (`changed_by` is null), as the system made the change. The statement skips an appointment that
   was cancelled, or got a recommendation, since it was read.
4. It publishes `appointment.recommendation-saved` to the durable `appointments` topic exchange: the appointment,
   whole, shaped as sh-appointment-service's API returns it (camelCase JSON, UTC instants). This works the same
   way as sh-medical-record-service's `medical-record.saved`.

The interval is shorter than the lookback, so a late or failed run misses nothing. Appointments that already have
a recommendation are not read again.

## Resiliency

Every call (PostgreSQL, OpenAI, RabbitMQ) is retried with exponential backoff: four attempts in all, after 1, 2
and 4 seconds by default. Each database call opens its own connection, so a retry after a dropped connection
starts clean. An appointment that still fails is left for the next run, which finds it again as long as it has
no recommendation. If the recommendation is saved but the event cannot be sent, the event is logged as lost.
sh-medical-record-service handles a lost event the same way. The RabbitMQ connection is restored automatically
after disconnects.

No service reads `appointment.recommendation-saved` yet. The event is published without the mandatory flag, so it
is dropped until a service binds a queue to it.

## Running

You need uv (Python 3.14), RabbitMQ, the `smart_health` database with sh-appointment-service's migrations applied,
and an OpenAI API key. Configure `.env` from `.env.example`:

```bash
uv sync
uv run --env-file .env sh-dummy-appointment-recommender
```

`python -m sh_dummy_appointment_recommender` works too.

| Variable | Default |
|----------|---------|
| `OPENAI_API_KEY` | required; without it no recommendation is written |
| `OPENAI_MODEL` | `gpt-4.1-mini` |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | `localhost`, `5439`, `smart_health` |
| `DB_USERNAME`, `DB_PASSWORD` | `postgres`, `postgres` |
| `RABBITMQ_URL` | `amqp://guest:guest@localhost:5672/` |
| `RECOMMENDATION_LOOKBACK_MINUTES` | `60` |
| `RECOMMENDATION_INTERVAL_MINUTES` | `15` |
| `RETRY_MAX_ATTEMPTS` | `4` |
| `RETRY_INITIAL_DELAY_SECONDS`, `RETRY_MULTIPLIER`, `RETRY_MAX_DELAY_SECONDS` | `1`, `2`, `10` |
| `LOG_LEVEL` | `INFO` |

## Tests

```bash
uv run pytest
```

The job's tests fake the database, OpenAI and RabbitMQ; they send no data anywhere and cost nothing. The
repository's tests start PostgreSQL in Docker with Testcontainers and are skipped when Docker is not running.
