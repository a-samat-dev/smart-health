# sh-medical-record-service

Owns the medical record of each visit: what the doctor recommended, and documents such as blood tests; and the
documents users upload themselves, with their AI analysis by sh-document-analyzer. Spring
Boot, PostgreSQL (schema `medical_record_service`, migrated by Flyway), RustFS for the files. Runs on port 8085;
clients reach it through sh-api-gateway under `/medical-record-service`, and every request needs an access token.

A patient's medical history is their visits, from sh-appointment-service, each with its record from here.

## Data

| Table                      | Columns                                                                             |
|----------------------------|-------------------------------------------------------------------------------------|
| `medical_records`          | `id`, `appointment_id` (unique: one record per visit), `doctor_id`, `client_id`, `recommendation`, `ai_recommendation` (`VARCHAR(4000)`), `visit_recommendation` (`VARCHAR(4000)`), `visit_recommended_at`, `created_at`, `updated_at` |
| `medical_record_documents` | `id`, `medical_record_id`, `document_url` (where the file is in RustFS), `file_name`, `content_type`, `file_size`, `created_at` |
| `documents`                | `id`, `owner_id`, `appointment_id` (null when not attached to a visit), `title`, `analysis_status`, `metadata` (`JSONB`, the latest analysis), `analysis_requested_at`, `analyzed_at`, `created_at` |
| `document_pages`           | `id`, `document_id` (deleted with it), `page_number` (from 1), `storage_key` (where the file is in RustFS), `file_name`, `content_type`, `file_size` |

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
`aiRecommendation` (at most 4000 characters, or null), `visitRecommendation` and `visitRecommendedAt` (advice from
sh-dummy-appointment-recommender, or null), `documents`, `createdAt` and `updatedAt`. A document has `id`, `fileName`, `contentType`, `fileSize` and
`createdAt`.

For other services only (the gateway refuses `/internal/**`):

| Method | Path | What it does | Success |
|--------|------|--------------|---------|
| PUT | `/internal/v1/appointments/{appointmentId}/medical-record/visit-recommendation` | sh-dummy-appointment-recommender: sets the visit's recommendation once, `{"doctorId", "clientId", "recommendation"}`, creating the record if the visit has none. It does not touch the doctor's `recommendation` | 201, 409 when the visit has one already |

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

## Documents

Documents users upload themselves, such as test results from another lab, under `/api/v1/documents`. Each has one
or more pages and may be attached to a visit.

| Method | Path                                 | What it does                                                       | Success |
|--------|--------------------------------------|--------------------------------------------------------------------|---------|
| GET    | `/api/v1/documents`                  | Your own documents, newest first; with `?appointmentId=`, those attached to that visit | 200 |
| POST   | `/api/v1/documents`                  | Uploads a document: multipart `files` parts, its pages in order, and optional `appointmentId` and `title` (at most 255 characters; the first file's name by default) | 201 |
| GET    | `/api/v1/documents/{id}`             | The document with its pages and analysis                           | 200     |
| GET    | `/api/v1/documents/{id}/pages/{pageNumber}` | Downloads a page; pages are numbered from 1                 | 200     |
| DELETE | `/api/v1/documents/{id}`             | Owner: deletes it with all its pages                               | 204     |
| POST   | `/api/v1/documents/{id}/analysis`    | Owner: has sh-document-analyzer analyze it; asking again afterwards analyzes it anew | 202, `analysisStatus` `ANALYZING` |

A document has `id`, `ownerId`, `appointmentId`, `title`, `pages` (each `pageNumber`, `fileName`, `contentType`,
`fileSize`), `analysisStatus` (`NOT_ANALYZED`, `ANALYZING`, `COMPLETED` or `FAILED`), `analysis`,
`analysisRequestedAt`, `analyzedAt` and `createdAt`. `analysis` is the latest completed one, or null: `documentType`,
`title`, `documentDate` (`YYYY-MM-DD` or null), `language`, `summary` and `findings`, each with `name`, `value`,
`unit`, `referenceRange` and `flag` (`LOW`, `NORMAL`, `HIGH`, `ABNORMAL` or null).

- **Pages**: 1 to 20 files, each a PDF, JPEG or PNG of at most 10 MB, and 50 MB in all; the kind is read from the
  file's first bytes.
- **Who**: the owner does everything. A document attached to a visit is also read by everyone sh-appointment-service
  lets see that visit: its patient, doctor and the patient's guardians. Attaching needs that same right.
- **Analysis**: the request answers 202 at once, and once it is committed a background thread sends the pages to
  sh-document-analyzer and saves its answer as the document's `metadata`, `COMPLETED`; clients poll
  `GET /api/v1/documents/{id}`. If the analyzer fails or refuses the document, it becomes `FAILED` and the last
  completed analysis stays. A second request while one runs is 409, unless the running one started over 10 minutes
  ago and was lost, such as in a restart.

| Status | When                                                                              |
|--------|-----------------------------------------------------------------------------------|
| 400    | No files, more than 20, or a file that is not a PDF, JPEG or PNG                  |
| 403    | Another user's document, or analyzing or deleting one you did not upload          |
| 404    | An unknown document, page or appointment                                          |
| 409    | An analysis is already running                                                    |
| 413    | A file over 10 MB, or over 50 MB in all                                            |
| 503    | sh-appointment-service or RustFS cannot be reached                                |

## Calls to other services

Creating a record reads the appointment from sh-appointment-service, `GET /api/v1/appointments/{id}`, directly
rather than through the gateway, to check the doctor and the start time. It passes the caller's id in
`X-User-Id`, so that service applies its own rule on who may see an appointment. Connection errors and 5xx
answers are retried three times with backoff (100 ms, 200 ms, 400 ms), behind a circuit breaker. Reading a
record, and changing one that exists, call no other service: the record keeps the visit's doctor and patient.
sh-appointment-service does not let a visit be moved or cancelled once it has started, so a record's visit
stays as it was. Documents attached to a visit ask the same endpoint whether the caller may see the visit.

Analyzing a document calls sh-document-analyzer, `POST /api/v1/analyses` with the pages as multipart `files` parts,
in the background. Each call waits up to `DOCUMENT_ANALYZER_TIMEOUT` (120 seconds) for the AI. Connection errors and
5xx answers are retried twice with backoff (1 s, 2 s), fewer than elsewhere because each attempt costs an AI call,
behind a circuit breaker; a 4xx answer, a document the analyzer cannot read, is not retried.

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
starts them) and sh-appointment-service running, and sh-document-analyzer to analyze documents.

```bash
mvn spring-boot:run
```

| Variable                  | Default                 |
|---------------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `APPOINTMENT_SERVICE_URL` | `http://localhost:8083` |
| `DOCUMENT_ANALYZER_URL`   | `http://localhost:8088` |
| `DOCUMENT_ANALYZER_TIMEOUT` | `120s`                |
| `MINIO_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | `http://localhost:9000`, `minioadmin`, `minioadmin` |
| `MINIO_BUCKET`            | `medical-documents`     |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | `localhost`, `5672`, `guest`, `guest` |
| `GATEWAY_URL`             | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL, RabbitMQ and RustFS in Docker with Testcontainers and stand in for sh-appointment-service and
sh-document-analyzer with stubs.
