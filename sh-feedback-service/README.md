# sh-feedback-service

Owns the ratings and reviews users leave about doctors and clinics. Spring Boot, PostgreSQL (schema
`feedback_service`, migrated by Flyway). Runs on port 8084; clients reach it through sh-api-gateway under
`/feedback-service`.

## API

| Method | Path                                 | Access token | What it does                                      | Success |
|--------|--------------------------------------|--------------|---------------------------------------------------|---------|
| POST   | `/api/v1/feedbacks`                  | yes          | Rates a doctor or a clinic: `{"doctorId" or "clinicId", "rating", "text"}`; `Location` points to it | 201 |
| GET    | `/api/v1/feedbacks/{id}`             | yes          | One feedback                                      | 200     |
| PUT    | `/api/v1/feedbacks/{id}`             | yes          | Changes your rating and review, or anyone's for an administrator: `{"rating", "text"}` | 200 |
| DELETE | `/api/v1/feedbacks/{id}`             | yes          | Deletes your feedback, or anyone's for an administrator | 204 |
| GET    | `/api/v1/doctors/{doctorId}/feedbacks?page=&size=` | **no** | A doctor's feedback, newest first; public | 200   |
| GET    | `/api/v1/doctors/{doctorId}/rating`  | **no**       | A doctor's average rating and how many rated them | 200     |
| GET    | `/api/v1/clinics/{clinicId}/feedbacks?page=&size=` | **no** | A clinic's feedback, newest first; public | 200   |
| GET    | `/api/v1/clinics/{clinicId}/rating`  | **no**       | A clinic's average rating and how many rated it   | 200     |
| GET    | `/api/v1/users/{userId}/feedbacks?page=&size=`     | yes    | The feedback you wrote, newest first; administrators list anyone's | 200 |

A feedback is about one doctor or one clinic. It has `id`, `authorId`, `authorName`, `doctorId` and `doctorName`
or `clinicId` and `clinicName`, `rating`, `text`, `createdAt` and `updatedAt`. The `rating` is required: whole
stars from 0 to 5. The `text`, the review, is optional and at most 2000 characters. A rating is
`{"average", "count"}`, with the average rounded to one decimal; it is `null`, with a count of 0, while nobody
has rated.

The names belong to the services that own them: authors' to sh-user-service, doctors' to sh-doctor-service and
clinics' to sh-clinic-service. A page of feedback looks them up with one call to each (`GET /internal/v1/users?ids=`,
`/internal/v1/doctors?ids=`, `/internal/v1/clinics?ids=`), so a renamed doctor or clinic shows the new name. While a
service cannot be reached its names are null, and the feedback is still listed. Lists take `page` (from 0) and `size` (1 to 100, default 20).

Writing a feedback needs the `PATIENT` role from the `X-User-Roles` header the gateway sets. Anyone else gets
403: doctors, who are not patients (an account is one or the other), and administrators.
Administrators manage all feedback instead: they change or delete anyone's, such as a rude review, and list
what any user wrote.

| Status | When                                                                  |
|--------|-----------------------------------------------------------------------|
| 400    | Invalid input, both or neither of `doctorId` and `clinicId`, feedback about yourself or a clinic you manage, or a clinic that is not active |
| 401    | No `X-User-Id` header on a request that needs one                     |
| 403    | Changing or deleting another user's feedback, or listing theirs, unless you are an administrator; writing one without the `PATIENT` role |
| 404    | A feedback, doctor or clinic that does not exist                      |
| 503    | sh-doctor-service, sh-clinic-service or sh-user-service cannot be reached |

## Calls to other services

Writing a feedback checks the doctor with sh-doctor-service, `GET /api/v1/doctors/{id}`, or the clinic with
sh-clinic-service, `GET /internal/v1/clinics/{id}`, and reads the author's name from sh-user-service's internal
endpoint. Each call goes directly to the service rather than through the gateway. Connection errors and 5xx
answers are retried three times with backoff (100 ms, 200 ms, 400 ms), behind a circuit breaker per service.

## Running

You need Java 21, Maven, and PostgreSQL with a `smart_health` database.

```bash
mvn spring-boot:run
```

| Variable             | Default                 |
|----------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `USER_SERVICE_URL`   | `http://localhost:8081` |
| `DOCTOR_SERVICE_URL` | `http://localhost:8082` |
| `CLINIC_SERVICE_URL` | `http://localhost:8086` |

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers and stand in for the other services with a stub.
