# sh-medical-record-service

Owns the medical record of each visit: what the doctor recommended, and documents such as blood tests. Spring
Boot, PostgreSQL (schema `medical_record_service`, migrated by Flyway), RustFS for the files. Runs on port 8085;
clients reach it through sh-api-gateway under `/medical-record-service`, and every request needs an access token.

A patient's medical history is their visits, from sh-appointment-service, each with its record from here.

## Data

| Table                      | Columns                                                                             |
|----------------------------|-------------------------------------------------------------------------------------|
| `medical_records`          | `id`, `appointment_id` (unique: one record per visit), `doctor_id`, `client_id`, `recommendation`, `created_at`, `updated_at` |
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

A record has `id`, `appointmentId`, `doctorId`, `clientId`, `recommendation` (at most 4000 characters, or null),
`documents`, `createdAt` and `updatedAt`. A document has `id`, `fileName`, `contentType`, `fileSize` and
`createdAt`.

### Who can do what

- **Writing**: only the visit's doctor, and only once its start time has passed. The first recommendation or
  document creates the record; the doctor can change the recommendation and add or remove documents later.
- **Documents**: a PDF, JPEG or PNG of at most 10 MB; the kind is read from the file's first bytes. Files are in
  a private bucket and only downloaded through this service.
- **Reading**: the visit's patient and doctor. Until the doctor writes something, the record is 404.

| Status | When                                                                          |
|--------|-------------------------------------------------------------------------------|
| 400    | Invalid input, a visit that has not started, or a file of the wrong kind      |
| 401    | No `X-User-Id` header                                                         |
| 403    | A visit that is not yours, or writing as anyone but its doctor                |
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

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database, RustFS (`infra/docker-compose.yml` starts it)
and sh-appointment-service running.

```bash
mvn spring-boot:run
```

| Variable                  | Default                 |
|---------------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5436`, `smart_health`, `postgres`, empty |
| `APPOINTMENT_SERVICE_URL` | `http://localhost:8083` |
| `MINIO_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | `http://localhost:9000`, `minioadmin`, `minioadmin` |
| `MINIO_BUCKET`            | `medical-documents`     |
| `GATEWAY_URL`             | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL and RustFS in Docker with Testcontainers and stand in for sh-appointment-service with a
stub.
