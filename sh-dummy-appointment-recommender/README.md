# sh-dummy-appointment-recommender

Python job that writes a recommendation for the patient for each appointment that started in the last hour and is
still `BOOKED`, saves it on the visit's medical record in sh-medical-record-service, and marks the appointment
`COMPLETED`. OpenAI writes the recommendation from the doctor's specialization and the patient's notes. The job then
announces it on RabbitMQ. It runs on a schedule, and its one endpoint runs it by hand. There is no mock output:
without `OPENAI_API_KEY` it writes nothing.

## Where the data lives

- The recommendation belongs to the visit's medical record. The job saves it through sh-medical-record-service's
  internal endpoint `PUT /internal/v1/appointments/{appointmentId}/medical-record/visit-recommendation`, which
  creates the record if the doctor has not written one yet, and keeps it in `medical_records.visit_recommendation`
  and `visit_recommended_at`. It is set once: the endpoint answers 409 when the visit has one already.
- The specialization's name belongs to sh-doctor-service; the job reads `GET /api/v1/specializations` once and
  keeps the list.
- **Direct database access (temporary).** The job still reads booked appointments, and completes them, in
  sh-appointment-service's `appointment_service` schema directly, rather than through that service's API. This
  shortcut breaks the one-schema-per-service rule. sh-appointment-service's Flyway migrations own the tables; the
  job writes only `appointments.status` (to `COMPLETED`) and `updated_at`, and inserts `appointment_history` rows.
  It changes `status` only on an appointment that is still `BOOKED`, in the same statement, so it never completes
  one that was cancelled. `tests/test_appointment_repository.py` runs the job's SQL on PostgreSQL with
  sh-appointment-service's migrations, so a schema change that breaks the job fails its tests.

## What a run does

The job runs on a cron schedule, `RECOMMENDATION_CRON` in `RECOMMENDATION_CRON_TIMEZONE`: by default `0 * * * *` in
UTC, at the start of every hour (14:00, 15:00 and so on). APScheduler runs it inside the service, next to the API,
so the one replica must stay up; it does not run at start.

1. It reads the appointments that started in the last `RECOMMENDATION_LOOKBACK_MINUTES` (60) and are `BOOKED`.
2. For each one, it looks up the specialization's name in sh-doctor-service, and OpenAI writes a short
   recommendation. Only the specialization name and the patient's notes are sent; names, ids and times are not.
   The temperature is 1.0, so the advice varies from one patient to the next. The prompt asks for general
   self-care advice: no diagnoses, medicines, doses or tests, and urgent care for symptoms that sound like an
   emergency.
3. It saves the recommendation on the visit's medical record in sh-medical-record-service.
4. One SQL statement sets the appointment's status to `COMPLETED`, bumps `updated_at` and adds a
   `RECOMMENDATION_ADDED` row, with status `COMPLETED`, to the appointment's history, with no user (`changed_by` is
   null), as the system made the change. A completed appointment can no longer be rescheduled or cancelled.
5. It publishes `appointment.recommendation-saved` to the durable `appointments` topic exchange: the appointment's
   columns, named as sh-appointment-service's API names them (camelCase JSON, UTC instants), with
   `recommendation` and `recommendedAt` from the medical record. This works the same way as
   sh-medical-record-service's `medical-record.saved`.

If the visit already has a recommendation, from a run that saved it but could not complete the appointment, the
job keeps it and only completes the appointment, without announcing it again. An appointment cancelled while its
recommendation was written is neither completed nor announced; its record keeps the recommendation.

With the defaults the run at 15:00 covers the appointments that started from 14:00 up to 15:00, so each hour is
read once. Completed appointments are not read again. A run that fails, or is missed because the service was down,
is not repeated: its hour is not covered unless you run the job by hand (below) before the next hour starts, or
set `RECOMMENDATION_LOOKBACK_MINUTES` longer than the hour, such as `120`, so each run also covers the hour before.

## Running the job by hand

`POST /api/v1/runs` does exactly what a scheduled run does, and answers once the run is over with how many
appointments got a recommendation:

```bash
curl -X POST http://localhost:8080/dummy-appointment-recommender/api/v1/runs
# {"recommended": 2}
```

It is public through the gateway, with no access token, while this service is a stand-in. Runs never overlap: a
request made during a scheduled run waits for it, and then finds only what that run left. A run that is cut off
because the client stops waiting still finishes. It answers 503 until the service has connected to RabbitMQ, or
when the appointments cannot be read. The gateway waits up to 5 minutes for it. The API documentation is at
http://localhost:8089/docs, and `/health` is for the probes.

## Resiliency

Every call (PostgreSQL, sh-doctor-service, sh-medical-record-service, OpenAI, RabbitMQ) is retried with
exponential backoff: four attempts in all, after 1, 2 and 4 seconds by default. Each database call opens its own
connection, so a retry after a dropped connection starts clean. An appointment that still fails stays `BOOKED`
and is left for the next run, which finds it again. If the recommendation is saved but the event cannot be sent, the event is logged as lost.
sh-medical-record-service handles a lost event the same way. The RabbitMQ connection is restored automatically
after disconnects.

sh-notification-service reads `appointment.recommendation-saved` and tells the patient, and their guardians, the
recommendation. The event is published without the mandatory flag, so it is dropped while no queue is bound to it,
such as before sh-notification-service has started once.

## Running

You need uv (Python 3.14), RabbitMQ, the `smart_health` database with sh-appointment-service's migrations applied,
sh-doctor-service, sh-medical-record-service and an OpenAI API key. Configure `.env` from `.env.example`:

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
| `DOCTOR_SERVICE_URL` | `http://localhost:8082` |
| `MEDICAL_RECORD_SERVICE_URL` | `http://localhost:8085` |
| `HTTP_TIMEOUT_SECONDS` | `10` |
| `RECOMMENDATION_LOOKBACK_MINUTES` | `60` |
| `RECOMMENDATION_CRON` | `0 * * * *` (minute hour day month weekday) |
| `RECOMMENDATION_CRON_TIMEZONE` | `UTC` |
| `RETRY_MAX_ATTEMPTS` | `4` |
| `RETRY_INITIAL_DELAY_SECONDS`, `RETRY_MULTIPLIER`, `RETRY_MAX_DELAY_SECONDS` | `1`, `2`, `10` |
| `HOST`, `PORT` | `0.0.0.0`, `8089` |
| `LOG_LEVEL` | `INFO` |

## Tests

```bash
uv run pytest
```

The job's tests fake the database, the services, OpenAI and RabbitMQ; they send no data anywhere and cost
nothing. The services client's tests answer its HTTP calls in memory. The
repository's tests start PostgreSQL in Docker with Testcontainers and are skipped when Docker is not running.
