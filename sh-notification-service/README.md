# sh-notification-service

Keeps what the other services tell a user, such as a clinic inviting a doctor, an invitation being accepted, or
an administrator approving a doctor's profile. The apps show them under the bell. Spring Boot, PostgreSQL (schema
`notification_service`, migrated by Flyway). Runs on port 8087; clients reach it through sh-api-gateway under
`/notification-service`, and every request needs an access token.

## Data

| Table           | Columns                                                                                    |
|-----------------|--------------------------------------------------------------------------------------------|
| `notifications` | `id`, `user_id`, `type` (such as `CLINIC_INVITATION`), `title`, `message`, `link` (a web app path to open, or null), `read_at` (null while unread), `created_at` |

## API

| Method | Path                                          | What it does                                                   | Success |
|--------|-----------------------------------------------|----------------------------------------------------------------|---------|
| GET    | `/api/v1/notifications?unread&page&size`      | Your notifications, newest first; `unread=true` only the unread ones. The page also has `unreadCount` | 200 |
| PATCH  | `/api/v1/notifications/{id}`                  | `{"read": true \| false}` marks one read or unread              | 200     |
| PATCH  | `/api/v1/notifications`                       | `{"read": true}` marks all of yours read                        | 204     |

A notification has `id`, `type`, `title`, `message`, `link`, `read` and `createdAt`. Users see only
their own: someone else's is 404.

For other services only (the gateway refuses `/internal/**`):

| Method | Path                         | What it does                                                         | Success |
|--------|------------------------------|----------------------------------------------------------------------|---------|
| POST   | `/internal/v1/notifications` | `{"userId", "type", "title", "message", "link"}` adds one for the user | 201     |

The senders today are sh-clinic-service (requests, decisions, hours, departures, clinic approval) and
sh-doctor-service (doctor approval and deactivation). They send best effort: a notification that cannot be sent
does not undo the change it is about.

## Messages

It also reads medical record events from RabbitMQ, exchange `medical-records` (topic), from queues it declares.

Each medical record a doctor saves, which sh-medical-record-service sends whole: routing key
`medical-record.saved`, queue `notification-service.medical-record-saved`. Each becomes a `MEDICAL_RECORD_SAVED`
notification for the visit's patient (`clientId`), linking to `/visits/{appointmentId}`, where the app offers to
analyze the record (`POST .../medical-record/analysis` on sh-medical-record-service). Every save notifies again.

The analyses that sh-medical-record-analyzer sends: routing key `medical-record.analyzed`, queue
`notification-service.medical-record-analyzed`:

```json
{"medicalRecordId": "…", "appointmentId": "…", "doctorId": "…", "clientId": "…", "riskLevel": "LOW",
 "summary": "…", "recommendations": ["…"], "analyzedAt": "2026-11-11T10:00:00Z"}
```

Each one becomes a `MEDICAL_RECORD_ANALYZED` notification for the visit's patient (`clientId`): the summary as
its message, linking to `/visits/{appointmentId}`. For both queues, if storing the notification fails, the message is retried three times, after 1, 2 and 4
seconds, and then moved to the queue's `.dlq`; one without a record id, visit, patient (or, for an analysis, a
summary) moves there at once. Delivery is at least once, so a redelivered message can notify the patient twice.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database and RabbitMQ (`infra/docker-compose.yml` starts
it). It calls no other service.

```bash
mvn spring-boot:run
```

| Variable      | Default                 |
|---------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | `localhost`, `5672`, `guest`, `guest` |
| `GATEWAY_URL` | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL and RabbitMQ in Docker with Testcontainers.
