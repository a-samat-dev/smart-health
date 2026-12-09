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

## Configured notifications

Patients (not doctors or administrators) manage pending AI and personal reminders separately from the inbox.
Future reminders are visible here even though they are excluded from the inbox and its unread count.
Administrator and other nonpatient roles receive 403. The gateway supplies `X-User-Id` and `X-User-Roles`.

| Method | Path | What it does |
|--------|------|--------------|
| GET | `/api/v1/notifications/reminders?groupByAppointment&appointmentId&page&size` | Pending reminders, earliest first; optionally sorted/grouped or filtered by appointment |
| POST | `/api/v1/notifications/reminders` | Creates one reminder or a finite series; returns 201 and the created occurrences |
| PUT | `/api/v1/notifications/reminders/{id}?scope=ONE\|SERIES` | Edits title, message and schedule; SERIES affects all remaining occurrences |
| DELETE | `/api/v1/notifications/reminders/{id}?scope=ONE\|SERIES` | Cancels selected pending deliveries; returns 204 |

Example creation (times must be in the future):

```json
{
  "title": "Evening walk",
  "message": "Time for a walk.",
  "scheduledAt": "2030-01-01T15:00:00Z",
  "timeZone": "Asia/Almaty",
  "appointmentId": null,
  "repeatUntil": "2030-01-07",
  "repeatEveryDays": 1
}
```

Omit `repeatUntil` for one notification; set `repeatEveryDays` to 1 for daily or 7 for weekly reminders. The end
date is inclusive in the selected IANA time zone. A series has at most 1000 occurrences, and local clock times
are preserved over daylight-saving transitions (a skipped local time moves to the next valid time).

`appointmentId` is optional. A linked appointment is verified through appointment-service as belonging to the
caller as patient, using retries with backoff and a circuit breaker. Its medical-record link is `/visits/{id}`.
The notification response includes `appointmentId`, `seriesId`, `scheduledAt`, `sentAt` and `timeZone`.

A series edit/delete requires an explicit scope, otherwise 400. Editing ONE detaches that occurrence, so later
series edits leave it alone. Editing SERIES changes text and local clock time across remaining occurrences;
changing the selected date shifts the remaining dates by the same number of calendar days. Its appointment
and recurrence range stay fixed; create a new series for a different range. All resulting times must be future.
Delivered reminders stay in history and cannot be edited; concurrent delivery or deletion returns 409. Editing
and cancellation lock rows in the same database used by delivery, so deletion prevents later scheduler sends.

Flyway V4 adds `appointment_id`, `series_id` and `time_zone`, backfills appointment links, and groups existing
identical AI reminder text into series. New analyses carry the patient's time zone; older reminders default to UTC.
Personal reminders linked to a visit stay independent of later AI analyses; unsent AI reminders are cancelled
when the doctor changes the recommendation, as before.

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

A patient under 18 may have guardians in sh-user-service (`GET /internal/v1/users/{id}/guardians`). Each of them
gets a copy of the patient's medical record notifications and reminders, with the type prefixed `DEPENDENT_`
(such as `DEPENDENT_MEDICAL_RECORD_REMINDER`), the title starting with the patient's name and in the guardian's
language, and the same visit link and send time. The copies offer no analysis and are not editable reminders,
and an edit of the recommendation cancels them with the patient's own. When sh-user-service cannot answer, the
patient's notification still goes out, without copies.

Recommendations that sh-dummy-appointment-recommender writes for visits, onto their medical records, arrive as
`appointment.recommendation-saved`, exchange `appointments` (topic), queue
`notification-service.appointment-recommendation-saved`. The message is the appointment's columns with
`recommendation` and `recommendedAt`; each creates an
immediate `APPOINTMENT_RECOMMENDATION` notification for `clientId`, titled "A recommendation for your visit", with
the recommendation as its text (cut to 1000 characters) and a link to `/visits/{id}`. Guardians get a
`DEPENDENT_APPOINTMENT_RECOMMENDATION` copy, as below. An appointment gets one recommendation, so a message
delivered again, for an appointment the patient already has one for, is ignored. A message without `id`,
`clientId`, `recommendation` or `recommendedAt` moves to the `.dlq`.

The listeners retry database failures with exponential backoff; invalid messages move to the corresponding `.dlq`.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database and RabbitMQ (`infra/docker-compose.yml` starts
it). It calls appointment-service when creating a reminder linked to an appointment.

```bash
mvn spring-boot:run
```

| Variable      | Default                 |
|---------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | `localhost`, `5672`, `guest`, `guest` |
| `FIREBASE_CREDENTIALS_PATH` | none: the Firebase service account key (JSON) pushes are sent with; without it they answer 503 |
| `APPOINTMENT_SERVICE_URL` | `http://localhost:8083`, for checking appointment ownership |
| `TEST_PUSH_USER_ID` | none: the patient `POST /test` notifies when it names nobody |
| `GATEWAY_URL` | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL and RabbitMQ in Docker with Testcontainers. Reminder tests cover ownership, roles,
single/series changes, cancellation, appointment links, recurrence limits and daylight-saving transitions.
Firebase and appointment-service are mocked in the reminder API tests.
