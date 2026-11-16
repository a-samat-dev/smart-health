# sh-notification-service

Keeps what the other services tell a user, such as a clinic inviting a doctor, an invitation being accepted, or
an administrator approving a doctor's profile. The apps show them under the bell. Spring Boot, PostgreSQL (schema
`notification_service`, migrated by Flyway). Runs on port 8087; clients reach it through sh-api-gateway under
`/notification-service`, and every request needs an access token.

## Data

| Table           | Columns                                                                                    |
|-----------------|--------------------------------------------------------------------------------------------|
| `device_tokens` | `token` (FCM registration token), `user_id`, `platform` (`ANDROID`), `updated_at`; a phone belongs to whoever signed in on it last |
| `notifications` | `id`, `user_id`, `type` (such as `CLINIC_INVITATION`), `title`, `message`, `link` (a web app path to open, or null), `read_at` (null while unread), `created_at` |

## API

| Method | Path                                          | What it does                                                   | Success |
|--------|-----------------------------------------------|----------------------------------------------------------------|---------|
| GET    | `/api/v1/notifications?unread&page&size`      | Your notifications, newest first; `unread=true` only the unread ones. The page also has `unreadCount` | 200 |
| PATCH  | `/api/v1/notifications/{id}`                  | `{"read": true \| false}` marks one read or unread              | 200     |
| PATCH  | `/api/v1/notifications`                       | `{"read": true}` marks all of yours read                        | 204     |

Push notifications to patients' Android phones, through Firebase Cloud Messaging:

| Method | Path                                  | What it does                                                                 | Success |
|--------|---------------------------------------|------------------------------------------------------------------------------|---------|
| POST   | `/api/v1/device-tokens`               | `{"token"}` registers your phone's FCM token. Patients only, else 403          | 204     |
| DELETE | `/api/v1/device-tokens/{token}`       | Stops pushes to that phone of yours, as on sign-out                           | 204     |
| POST   | `/test?userId`                        | Sends the patient (or `TEST_PUSH_USER_ID`) "Hello world" with Yes and No buttons; 404 if they have no phone, 503 without Firebase | 200 |
| POST   | `/test/yes`                           | The app sends it when you tap Yes; logged                                     | 204     |

A push carries `type`, `title`, `body`, `userId` (the app shows it only to that user) and `actions`, its
buttons as JSON, at most three: `[{"id": "yes", "label": "Yes", "method": "POST", "path":
"/notification-service/test/yes"}, {"id": "no", "label": "No"}]`. Tapping one with a `path` makes the app send that
request through the gateway as the user; the app only calls paths of the services (`/<name>-service/…`). One
without only dismisses the notification.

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

Changed recommendations arrive as `medical-record.saved`, queue `notification-service.medical-record-saved`.
A nonempty recommendation creates a `MEDICAL_RECORD_SAVED` notification for `clientId` with the exact text:
"You got recommendations from a doctor, do you want us to analyze it?" It links to `/visits/{appointmentId}`.
The push has Yes (`POST /medical-record-service/api/v1/appointments/{appointmentId}/medical-record/analysis`)
and No (dismiss) buttons. The app supplies its time zone with the Yes request. Clearing a recommendation cancels
pending reminders without offering an analysis.

Analyses arrive as `medical-record.analyzed`, queue `notification-service.medical-record-analyzed`:

```json
{"requestId":"…", "medicalRecordId":"…", "appointmentId":"…", "doctorId":"…", "clientId":"…",
 "recordUpdatedAt":"2026-11-14T10:00:00Z", "requestedAt":"2026-11-14T10:01:00Z",
 "recommendation":"Follow the doctor's instructions.",
 "notifications":[{"datetime":"2026-11-14T15:00:00Z", "text":"Time for your prescribed evening walk."}],
 "analyzedAt":"2026-11-14T10:01:30Z"}
```

Each creates an immediate `MEDICAL_RECORD_ANALYZED` notification and one `MEDICAL_RECORD_REMINDER` per future
reminder. An empty `notifications` array creates no reminders. Saved-record timestamps and analysis-request
timestamps are tracked under a per-record database lock in `medical_record_notification_states`, so redelivery
does not duplicate notifications and old results cannot revive reminders cancelled by a later edit.

`notifications` also stores `medical_record_id`, `scheduled_at`, `sent_at`, `cancelled_at`, `next_attempt_at` and
`attempts`. Future or cancelled notifications are excluded from listing, unread counts and marking all read.
`NotificationScheduler` runs every minute (`push.delivery-cron`, default `0 * * * * *`), taking up to 100 due
notifications. This includes new consent/analysis pushes, so those arrive within about a minute. Each delivery
locks its notification, sends the push and marks it sent. Firebase failures stay pending with exponential backoff
(1, 2, 4, … up to 60 minutes); one failure does not stop the other deliveries. With no registered phone, delivery
is completed and the notification is still available in the app. A crash after Firebase accepts a push but before
the database commit can cause that push to be repeated; Firebase and PostgreSQL do not share a transaction.

The listeners retry database failures with exponential backoff; invalid messages move to the corresponding `.dlq`.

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
| `FIREBASE_CREDENTIALS_PATH` | none: the Firebase service account key (JSON) pushes are sent with; without it they answer 503 |
| `TEST_PUSH_USER_ID` | none: the patient `POST /test` notifies when it names nobody |
| `GATEWAY_URL` | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL and RabbitMQ in Docker with Testcontainers.
