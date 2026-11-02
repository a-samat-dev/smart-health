# sh-feedback-service

Owns the feedback users leave about doctors. Spring Boot, PostgreSQL (schema `feedback_service`, migrated by
Flyway). Runs on port 8084; clients reach it through sh-api-gateway under `/feedback-service`.

## API

| Method | Path                                 | Access token | What it does                                      | Success |
|--------|--------------------------------------|--------------|---------------------------------------------------|---------|
| POST   | `/api/v1/feedbacks`                  | yes          | Leaves feedback about a doctor: `{"doctorId", "text"}`; `Location` points to it | 201 |
| GET    | `/api/v1/feedbacks/{id}`             | yes          | One feedback                                      | 200     |
| PUT    | `/api/v1/feedbacks/{id}`             | yes          | Changes your feedback's text: `{"text"}`          | 200     |
| DELETE | `/api/v1/feedbacks/{id}`             | yes          | Deletes your feedback                             | 204     |
| GET    | `/api/v1/doctors/{doctorId}/feedbacks?page=&size=` | **no** | A doctor's feedback, newest first; public | 200   |
| GET    | `/api/v1/users/{userId}/feedbacks?page=&size=`     | yes    | The feedback you wrote, newest first      | 200   |

A feedback has `id`, `authorId`, `authorName`, `doctorId`, `doctorName`, `text` (at most 2000 characters),
`rating`, `createdAt` and `updatedAt`. Users only write the text. **`rating` is always `null` for now**: it
will be worked out from the text later (for example with an LLM), so the column and field exist already.

The author's and doctor's names are copied in when the feedback is written, so listing a doctor's feedback
needs no calls to other services. Lists take `page` (from 0) and `size` (1 to 100, default 20).

| Status | When                                                                  |
|--------|-----------------------------------------------------------------------|
| 400    | Invalid input, or feedback about yourself                             |
| 401    | No `X-User-Id` header on a request that needs one                     |
| 403    | Changing or deleting another user's feedback, or listing theirs       |
| 404    | A feedback or doctor that does not exist                              |
| 503    | sh-doctor-service or sh-user-service cannot be reached                |

## Calls to other services

Writing a feedback checks the doctor with sh-doctor-service and reads the author's name from
sh-user-service's internal endpoint, directly rather than through the gateway. Connection errors and 5xx
answers are retried three times with backoff (100 ms, 200 ms, 400 ms), behind a circuit breaker per service.

## Running

You need Java 21, Maven, and PostgreSQL with a `smart_health` database.

```bash
mvn spring-boot:run
```

| Variable             | Default                 |
|----------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5436`, `smart_health`, `postgres`, empty |
| `USER_SERVICE_URL`   | `http://localhost:8081` |
| `DOCTOR_SERVICE_URL` | `http://localhost:8082` |

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers and stand in for the other services with a stub.
