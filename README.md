# Smart Health

Each folder here is a separate system with its own build, configuration and README:

| System                                           | Port | What it does                                                            |
|--------------------------------------------------|------|-------------------------------------------------------------------------|
| [sh-api-gateway](sh-api-gateway)                 | 8080 | Checks access tokens and routes requests to the services                |
| [sh-user-service](sh-user-service)               | 8081 | Sign-up, sign-in, token refresh, user accounts and their roles: patient, doctor, clinic admin, administrator |
| [sh-doctor-service](sh-doctor-service)           | 8082 | Doctor profiles: license, specializations, address, working hours, approval |
| [sh-appointment-service](sh-appointment-service) | 8083 | Doctors' slots at their practice and at clinics, and booking and listing appointments |
| [sh-feedback-service](sh-feedback-service)     | 8084 | Ratings (0 to 5 stars) and reviews of doctors and clinics; public         |
| [sh-medical-record-service](sh-medical-record-service) | 8085 | A medical record for each visit: the doctor's recommendation, blood tests and other documents |
| [sh-clinic-service](sh-clinic-service)           | 8086 | Clinic profiles and admins, their doctors with hours there, invitations and requests to join |
| [sh-notification-service](sh-notification-service) | 8087 | Notifications the services send users, such as an invitation or an approval |
| [sh-medical-record-analyzer](sh-medical-record-analyzer) | –  | Python worker that analyzes the medical records patients ask about |
| [sh-document-analyzer](sh-document-analyzer)     | 8088 | FastAPI service that reads the documents patients upload with AI, for sh-medical-record-service |
| [sh-dummy-appointment-recommender](sh-dummy-appointment-recommender) | 8089 | Python job that writes AI recommendations for the booked appointments of the last hour to their medical records; `POST /dummy-appointment-recommender/api/v1/runs` runs it now |
| [sh-chatbot-service](sh-chatbot-service)         | 8091 | LangGraph chatbot that answers patients' questions about their profile, appointments, medical records and documents, with conversation memory in PostgreSQL |
| [sh-web-app](sh-web-app)                         | 5173 | React app: accounts, doctors, clinics, booking, appointment calendar, medical history, AI assistant, reviews, notifications, administration |
| [sh-mobile-app](sh-mobile-app)                   | –    | Flutter app for iOS and Android with the same features as sh-web-app      |

```
browser, mobile app ──► sh-api-gateway ──┬──► sh-user-service ────────► PostgreSQL (schema user_service)
                                         │        └─► sh-notification-service
                                         ├──► sh-doctor-service ──────► PostgreSQL (schema doctor_service), RustFS
                                         │        ├─► sh-user-service
                                         │        └─► sh-notification-service
                                         ├──► sh-clinic-service ──────► PostgreSQL (schema clinic_service)
                                         │        ├─► sh-user-service
                                         │        ├─► sh-doctor-service
                                         │        └─► sh-notification-service
                                         ├──► sh-appointment-service ─► PostgreSQL (schema appointment_service)
                                         │        ├─► sh-doctor-service
                                         │        ├─► sh-clinic-service
                                         │        └─► sh-user-service
                                         ├──► sh-feedback-service ────► PostgreSQL (schema feedback_service)
                                         │        ├─► sh-doctor-service
                                         │        ├─► sh-clinic-service
                                         │        └─► sh-user-service
                                         ├──► sh-medical-record-service ─► PostgreSQL (schema medical_record_service), RustFS
                                         │        ├─► sh-appointment-service
                                         │        └─► sh-document-analyzer ──► OpenAI
                                         ├──► sh-chatbot-service ─────► PostgreSQL (schema chatbot_service), OpenAI
                                         │        ├─► sh-user-service
                                         │        ├─► sh-appointment-service
                                         │        └─► sh-medical-record-service
                                         └──► sh-notification-service ─► PostgreSQL (schema notification_service)

Through RabbitMQ (exchange medical-records):

sh-medical-record-service ── medical-record.saved ──────────────► sh-notification-service
sh-medical-record-service ── medical-record.analysis-requested ──► sh-medical-record-analyzer
sh-medical-record-analyzer ── medical-record.analyzed ───────────► sh-notification-service, sh-medical-record-service
sh-dummy-appointment-recommender ── appointment.recommendation-saved ──► sh-notification-service
```

Each service owns its schema and its data: other services keep only ids and ask the owner for names, such as a
page of appointments asking sh-user-service, sh-doctor-service and sh-clinic-service once each. The one exception
is the temporary sh-dummy-appointment-recommender, which reads and completes appointments in sh-appointment-service's
schema. The services call each other directly over
HTTP, with retries and circuit breakers. The services' `/internal/**` endpoints are only for each other: the
gateway refuses those paths.

Medical record analysis runs through RabbitMQ instead, so no request waits for it:

1. A doctor saves a visit's medical record. Once it is committed, sh-medical-record-service sends the whole
   record, as its API returns it, to the `medical-records` topic exchange as `medical-record.saved`.
2. sh-notification-service reads it and tells the visit's patient, offering to analyze the record.
3. The patient taps Yes on the Android push (No dismisses it), or agrees on the mobile visit screen: `POST /api/v1/appointments/{appointmentId}/medical-record/analysis` on
   sh-medical-record-service, which answers 202 and sends the whole record as `medical-record.analysis-requested`.
4. sh-medical-record-analyzer reads it from its queue and sends the doctor’s recommendation to OpenAI with
   temperature 0, obtaining a structured recommendation and optional timed reminders. It publishes the result
   as `medical-record.analyzed`. Configure `OPENAI_API_KEY` in the analyzer; `OPENAI_MODEL` defaults to `gpt-4.1-mini`.
5. sh-notification-service stores the result notification and any future reminders, then delivers due pushes
   every minute. sh-medical-record-service saves `ai_recommendation` (`VARCHAR(4000)`) on the record and exposes
   the analysis at `GET .../medical-record/analysis`. Reminders use the patient’s time zone and cover at most
   seven future days by default (`REMINDER_HORIZON_DAYS`, configurable from 1 to 30).

Each consumer declares its own durable queue and a dead-letter queue next to it (`<queue>.dlq`). A message that
still fails after retries with exponential backoff, or that no retry can fix, moves there to be looked at
instead of being lost or retried forever. Medical record notifications deduplicate redelivered events and cancel unsent reminders after a doctor edits
the recommendation. The notification scheduler sends due pushes every minute. Each service's README has the details.

Clients reach each service through the gateway under the service's name: `/user-service/**`,
`/doctor-service/**`, `/appointment-service/**`, `/feedback-service/**`, `/medical-record-service/**`,
`/clinic-service/**` and `/notification-service/**`. The gateway removes the name, so the services' own paths,
which their READMEs list, start with `/api/v1`. It passes the signed-in user's id and roles on in the
`X-User-Id` and `X-User-Roles` headers.

## Patient documents

Besides the documents a doctor adds to a visit's medical record, users upload documents of their own, such as
test results from another lab, on the My documents page. A document has 1 to 20 pages, each a PDF, JPEG or PNG of
at most 10 MB, and may be attached to a visit, whose patient, doctor and the patient's guardians then see it on the
visit's page. The list shows each document's creation date and links to its visit. On a document's page its owner
deletes it, or presses Analyze using AI: sh-medical-record-service answers at once and sends the pages in the
background to sh-document-analyzer, which reads them with OpenAI and returns the kind of document, its date, a
plain-language summary and the values it lists. The result is saved as the document's metadata (`JSONB`), and the
page shows it when it is ready. See [sh-medical-record-service](sh-medical-record-service/README.md#documents)
and [sh-document-analyzer](sh-document-analyzer/README.md).

## Roles

| Role           | Who has it                                   | What it allows                                              |
|----------------|----------------------------------------------|-------------------------------------------------------------|
| `PATIENT`      | Everyone who signs up                        | Booking appointments, a medical history, rating doctors and clinics |
| `DOCTOR`       | Users who registered as a doctor, in place of `PATIENT` | Everything `PATIENT` allows, and seeing patients at their practice and clinics |
| `CLINIC_ADMIN` | Users who registered a clinic, besides `PATIENT` or `DOCTOR` | Managing their own clinics, their doctors and join requests; not other clinics |
| `ADMIN`        | The emails in `ADMIN_EMAILS` of sh-user-service, alone | Managing everything: users, doctors, every clinic and its doctors, appointments and feedback |

New doctors and clinics wait for an administrator to approve them before patients see them. The administrator
page lists the activation requests, the clinics and doctors waiting, to activate or reject, and deactivates and
reactivates them later. Administrators are not patients: they hold no other role, and the services refuse their
bookings, feedback, doctor registration and clinics. Medical records stay between a visit's patient and doctor,
and notifications with the user they are for, except that a patient's guardians see them too.

## Patients under 18 and their guardians

Signing up asks for a phone number and a date of birth, both required. A patient whose date of birth makes them under 18 cannot book or reschedule appointments, nor become a doctor or
a clinic admin. On the My guardians page they find an adult by name or email and ask them to be their guardian;
the adult accepts or declines on their Dependents page. A guardian books appointments for their dependents,
reschedules and cancels them, sees their medical history and gets a copy of their medical record notifications,
and can stop being their guardian. The dependent sees their own history and notifications and can cancel their
own appointments. A dependent has at most 2 guardians and a guardian at most 10 dependents. sh-user-service keeps
the guardianships; sh-appointment-service and sh-notification-service ask it who a patient's guardians are.

For testing, the SQL files in [testing-data](testing-data/README.md) clear the services' data and fill them with
1,000,000 users, 500 clinics and their doctors and appointments, and one administrator, `admin@test.com`.

The services share no secrets. sh-user-service signs access tokens with its RSA private key and
publishes the public key at `/.well-known/jwks.json`. sh-api-gateway verifies tokens with the keys it
fetches from there.

## Running everything locally

The quickest way is one script, which starts PostgreSQL, RabbitMQ and RustFS in Docker and every service from
source on this machine, in dependency order, waiting for each:

```bash
scripts/run-local.sh start
```

`scripts/run-local.sh status` shows what is up, `scripts/run-local.sh logs sh-user-service` follows one service's
log, and `scripts/run-local.sh stop` stops the services (the Docker infrastructure keeps running, with its data).
Logs go to `.local-run/logs`. It needs Java 21, Maven, uv, Node.js and Docker; settings such as `ADMIN_EMAILS`
come from the shell or a `.env` in the repository root, and the Python services read their own `.env` for
`OPENAI_API_KEY`. The root `docker-compose.yml` runs the same stack in containers instead; use one or the other,
as they bind the same ports.

To start the pieces by hand instead:

You need PostgreSQL with a `smart_health` database on port 5439, RustFS, an S3-compatible store, on port
9000, and RabbitMQ on port 5672, which `infra/docker-compose.yml` starts:

```bash
docker compose -f infra/docker-compose.yml up -d
```

The services sign in to its PostgreSQL as `postgres` with the password `postgres`. If another PostgreSQL already
uses port 5439, stop it, or set `DB_PORT` both for `docker compose` and for the services. To use only some of the
containers, name them, such as `docker compose -f infra/docker-compose.yml up -d rustfs rabbitmq`.

The RustFS console is at http://localhost:9001/rustfs/console/ (`minioadmin` / `minioadmin`). Then start
sh-notification-service and sh-user-service, then sh-doctor-service, sh-clinic-service, sh-appointment-service,
sh-feedback-service and sh-medical-record-service, then sh-medical-record-analyzer and sh-document-analyzer, then sh-api-gateway, then
sh-web-app, each as its README describes. Start sh-notification-service and sh-medical-record-analyzer once before
saving medical records: they declare the queues, and until then RabbitMQ has nowhere to put the messages. Then open http://localhost:5173. Set `ADMIN_EMAILS` for sh-user-service to the email of the account
that should approve doctors and clinics. For the mobile app, see
[sh-mobile-app](sh-mobile-app/README.md).

## Patient reminder management

Patients can manage upcoming AI and personal reminders in the mobile and web Notifications/Alerts → Configured
view: group by appointment, follow medical-record links, edit/delete one occurrence or all remaining occurrences,
and create a one-time or daily/weekly reminder between selected dates. Recurrence preserves local clock time.
The notification service owns this data; Flyway V4 adds appointment, series and time-zone metadata. Appointment
ownership checks call appointment-service over HTTP with retries and a circuit breaker.
