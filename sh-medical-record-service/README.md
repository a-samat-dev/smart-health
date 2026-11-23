# sh-medical-record-service

Owns the medical record of each visit: what the doctor recommended, and documents such as blood tests. Spring
Boot, PostgreSQL (schema `medical_record_service`, migrated by Flyway), RustFS for the files. Runs on port 8085;
clients reach it through sh-api-gateway under `/medical-record-service`, and every request needs an access token.

A patient's medical history is their visits, from sh-appointment-service, each with its record from here.

## Data

| Table                      | Columns                                                                             |
|----------------------------|-------------------------------------------------------------------------------------|
| `medical_records`          | `id`, `appointment_id` (unique: one record per visit), `doctor_id`, `client_id`, `recommendation`, `ai_recommendation` (`VARCHAR(4000)`), `created_at`, `updated_at` |
| `medical_record_documents` | `id`, `medical_record_id`, `document_url` (where the file is in RustFS), `file_name`, `content_type`, `file_size`, `created_at` |

## API

All paths are under the visit: `/api/v1/appointments/{appointmentId}/medical-record`.

| Method | Path                         | What it does                                                         | Success  |
|--------|------------------------------|----------------------------------------------------------------------|----------|
| GET    | `.../medical-record`         | The record, with its documents oldest first                          | 200      |
| PUT    | `.../medical-record`         | Doctor: sets the recommendation, `{"recommendation"}`; empty clears it | 201 when it creates the record, else 200 |
| POST   | `.../medical-record/documents` | Doctor: attaches a file, multipart with a `file` part              | 201      |
| GET    | `.../medical-record/documents/{documentId}` | Downloads a document                                  | 200      |
| DELETE | `.../medical-record/documents/{documentId}` | Doctor: removes a document                            | 204      |
| POST   | `.../medical-record/analysis` | Patient: asks for the current stored recommendation to be analyzed; optional `{"timeZone":"Asia/Almaty"}` (IANA, UTC by default); sends it to sh-medical-record-analyzer. Asking again analyzes it anew | 202, status `REQUESTED` |
| GET    | `.../medical-record/analysis` | The analysis: `status` (`REQUESTED`, then `COMPLETED`), `recommendation`, `requestedAt`, `analyzedAt` | 200, 404 until the patient asks |

A record has `id`, `appointmentId`, `doctorId`, `clientId`, `recommendation` (at most 4000 characters, or null),
`aiRecommendation` (at most 4000 characters, or null), `documents`, `createdAt` and `updatedAt`. A document has `id`, `fileName`, `contentType`, `fileSize` and
`createdAt`.

### Who can do what

- **Writing**: only the visit's doctor, and only once its start time has passed. The first recommendation or
  document creates the record; the doctor can change the recommendation and add or remove documents later.
- **Documents**: a PDF, JPEG or PNG of at most 10 MB; the kind is read from the file's first bytes. Files are in
  a private bucket and only downloaded through this service.
- **Reading**: the visit's patient and doctor, and the patient's guardians, whom sh-appointment-service lets see
  the visit. Until the doctor writes something, the record is 404.

| Status | When                                                                          |
|--------|-------------------------------------------------------------------------------|
| 400    | Invalid input, a visit that has not started, or a file of the wrong kind      |
| 401    | No `X-User-Id` header                                                         |
| 403    | A visit that is not yours or your dependent's, or writing as anyone but its doctor |
| 404    | An unknown appointment, a visit without a record yet, or an unknown document  |
| 409    | Two requests created the same visit's record at once; send it again           |
| 413    | A file over 10 MB                                                             |
| 503    | sh-appointment-service or RustFS cannot be reached                            |

## Calls to other services

Creating a record reads the appointment from sh-appointment-service, `GET /api/v1/appointments/{id}`, directly
rather than through the gateway, to check the doctor and the start time. It passes the caller's id in
`X-User-Id`, so that service applies its own rule on who may see an appointment. Connection errors and 5xx
answers are retried three times with backoff (100 ms, 200 ms, 400 ms), behind a circuit breaker. Reading a
record, and changing one that exists, call no other service: the record keeps the visit's doctor and patient.
sh-appointment-service does not let a visit be moved or cancelled once it has started, so a record's visit
stays as it was.

## Messages

All on the `medical-records` topic exchange, as JSON.

| Direction | Routing key | For | When |
|-----------|-------------|-----|------|
| Sends | `medical-record.saved` | sh-notification-service, which offers the patient an analysis | the doctor saves the recommendation |
| Sends | `medical-record.analysis-requested` | sh-medical-record-analyzer | the patient asks for the analysis |
| Reads | `medical-record.analyzed`, queue `medical-record-service.medical-record-analyzed`, which it declares | – | the analyzer's result, stored for `GET .../analysis` |

Both messages it sends carry the whole record, as `GET /api/v1/appointments/{appointmentId}/medical-record`
returns it, once the change is committed:

```json
{"id": "…", "appointmentId": "…", "doctorId": "…", "clientId": "…", "recommendation": "Rest",
 "documents": [{"id": "…", "fileName": "blood-test.pdf", "contentType": "application/pdf", "fileSize": 102400,
                "createdAt": "…"}],
 "createdAt": "2026-11-11T10:00:00Z", "updatedAt": "2026-11-11T10:05:00Z"}
```

Attaching or removing a document sends nothing. An unchanged recommendation also sends nothing. Changing or clearing
the recommendation clears `aiRecommendation` and sends the updated record; notification-service cancels old reminders.
Analysis requests additionally carry `requestId`, `requestedAt` and `timeZone`. Only the patient can request them;
a blank recommendation or invalid time zone answers 400. The analyzer sends only the recommendation text to OpenAI,
not the attached files, patient identifiers or document metadata.

Sending is retried three times with backoff (200 ms, 400 ms, 800 ms). If RabbitMQ still cannot be reached, the
change stays saved and the service logs an error: a request does not fail because of a message. The consumers
declare the queues the messages go to, so they must have started once before; until then RabbitMQ drops them.

The analyzer's result looks like this:

```json
{"requestId":"…", "medicalRecordId":"…", "appointmentId":"…", "doctorId":"…", "clientId":"…",
 "recordUpdatedAt":"2026-11-14T10:00:00Z", "requestedAt":"2026-11-14T10:01:00Z",
 "recommendation":"The AI explanation of the doctor's recommendation.",
 "notifications":[{"datetime":"2026-11-14T15:00:00Z", "text":"Time for your prescribed evening walk."}],
 "analyzedAt":"2026-11-14T10:01:30Z"}
```

The current request's result is saved in `medical_records.ai_recommendation` and the analysis becomes `COMPLETED`.
Duplicate results and results for old requests, changed records or unknown records are ignored. Malformed results
move to `medical-record-service.medical-record-analyzed.dlq`. Database failures are retried with exponential backoff.
The legacy `summary` response mirrors `recommendation`; old mock risk and recommendation-list fields remain null.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database, RustFS and RabbitMQ (`infra/docker-compose.yml`
starts them) and sh-appointment-service running.

```bash
mvn spring-boot:run
```

| Variable                  | Default                 |
|---------------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `APPOINTMENT_SERVICE_URL` | `http://localhost:8083` |
| `MINIO_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | `http://localhost:9000`, `minioadmin`, `minioadmin` |
| `MINIO_BUCKET`            | `medical-documents`     |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | `localhost`, `5672`, `guest`, `guest` |
| `GATEWAY_URL`             | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL, RabbitMQ and RustFS in Docker with Testcontainers and stand in for sh-appointment-service with a
stub.
