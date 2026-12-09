# sh-doctor-service

Owns doctor profiles: registering as a doctor with a license, specializations, the address and contacts of
the practice, working hours and days off. Spring Boot, PostgreSQL (schema `doctor_service`, migrated by
Flyway), license files in RustFS. Runs on port 8082.

## API

All requests come through sh-api-gateway, under `/doctor-service`: clients call
`/doctor-service/api/v1/...`, and the gateway passes the request on as `/api/v1/...`. It checks the access
token. Swagger UI:
http://localhost:8080/swagger-ui.html (through the gateway) or http://localhost:8082/swagger-ui.html.

| Method | Path                                    | What it does                                                    | Success |
|--------|-----------------------------------------|-----------------------------------------------------------------|---------|
| GET    | `/api/v1/specializations`               | The specializations a doctor can choose from, by name           | 200     |
| POST   | `/api/v1/doctors`                       | Registers the caller as a doctor; `Location` points to the profile | 201  |
| GET    | `/api/v1/doctors?name=&specializationId=&country=&city=&status=&page=&size=` | Active doctors by name, filtered (see below); `status` is for administrators | 200 |
| GET    | `/api/v1/locations`                     | The countries, each with its cities, that have doctors          | 200     |
| GET    | `/api/v1/doctors/{userId}`              | A doctor's profile                                              | 200     |
| PUT    | `/api/v1/doctors/{userId}`              | Replaces your profile, or any doctor's for an administrator     | 200     |
| GET    | `/api/v1/doctors/{userId}/license-file` | Downloads a doctor's license PDF                                | 200     |
| PUT    | `/api/v1/doctors/{userId}/license-file` | Replaces your license PDF, or any doctor's for an administrator | 204     |
| PUT    | `/api/v1/doctors/{userId}/status`       | Administrator: activates, rejects, deactivates or reactivates, `{"status": "ACTIVE" \| "INACTIVE"}` | 200 |

A doctor profile is identified by the doctor's user id: a user has at most one. The doctor changes their
profile and replaces its license file; administrators manage everything, so they can do both for any doctor.
Administrators are not patients or doctors themselves, so they cannot register as doctors (403). Registering
replaces the user's `PATIENT` role with `DOCTOR`, which allows everything `PATIENT` does.

### Approval

A new profile is `PENDING`: an administrator (the `ADMIN` role, from the `X-User-Roles` header) checks the
license and sets it `ACTIVE`, or later `INACTIVE` to take the doctor off the platform. Until it is active, only
the doctor and administrators can see the profile and its license file; to everyone else it is 404, and it is
left out of lists and locations. Once active, anyone signed in can read it and view the license, so patients can
check a doctor's credentials. The doctor is notified through sh-notification-service when the status changes.
Administrators can filter the list by `status`.

The activation requests are `GET /api/v1/doctors?status=PENDING`. On one, `ACTIVE` activates the doctor and
`INACTIVE` rejects them; the notification is `DOCTOR_APPROVED` or `DOCTOR_REJECTED`. On an active doctor,
`INACTIVE` deactivates them (`DOCTOR_DEACTIVATED`), and `ACTIVE` reactivates a deactivated one. `PENDING` cannot
be set (400).

### Filtering the list of doctors

Every filter is optional, and they combine:

- `name`: words of the doctor's name in any order and case; each must appear in the first or last name, so
  `nurl aig` finds Aigerim Nurlanova.
- `specializationId`: doctors with that specialization.
- `country`: the country's full name, in any case.
- `city`: part of the city's name, in any case.

`GET /api/v1/locations` lists the countries and cities that have doctors, so a client can offer only choices
that find someone.

### Registering as a doctor

`POST /api/v1/doctors` takes `multipart/form-data` with two parts: `doctor`, the profile as JSON, and
`licenseFile`, the license as a PDF of at most 10 MB.

```bash
curl -X POST http://localhost:8080/api/v1/doctors \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -F 'licenseFile=@license.pdf;type=application/pdf' \
  -F 'doctor={
        "licenseNumber": "KZ-0042",
        "specializationIds": [3, 5],
        "address": {"country": "Kazakhstan", "city": "Almaty", "street": "Abay Avenue", "houseNumber": "52A"},
        "contactEmail": "clinic@example.com",
        "contactPhone": "+7 727 123 45 67",
        "workingHours": {"start": "09:00", "end": "17:00"},
        "daysOff": ["SATURDAY", "SUNDAY"],
        "timeZone": "Asia/Almaty"
      };type=application/json'
```

- `specializationIds`: at least one id from `GET /api/v1/specializations`.
- `workingHours`: `HH:mm` in the doctor's `timeZone`, ending after they start on the same day. sh-appointment-service
  cuts them into appointment slots.
- `daysOff`: days of the week without appointments, at most six.

The service copies the user's first and last name from sh-user-service, stores the license file, saves the
profile as `PENDING`, and then gives the user the `DOCTOR` role in sh-user-service. That change comes last: if
it fails, the profile is rolled back and the user stays a client. The name is kept here so doctors can be
searched by it; when the doctor renames their account, sh-user-service sends the new name to
`PUT /internal/v1/doctors/{userId}/name`. Other services do not copy doctors' names: they ask this service.

### Internal endpoints

For other services only; the gateway refuses `/doctor-service/internal/**`.

| Method | Path                                  | Called by | What it does | Success |
|--------|---------------------------------------|-----------|--------------|---------|
| GET    | `/internal/v1/doctors?ids=`           | sh-appointment-service, sh-feedback-service, sh-clinic-service | Up to 200 doctors' profiles at once, whatever their status, leaving out unknown ids, for a page's names | 200 |
| PUT    | `/internal/v1/doctors/{userId}/name`  | sh-user-service | Renames the doctor, `{"firstName", "lastName"}`; 404 if the user is not a doctor | 204 |

### Errors

Errors have one shape: `{"timestamp", "status", "error", "message", "path", "details"}`, where `details`
lists rejected fields.

| Status | When                                                                                    |
|--------|-----------------------------------------------------------------------------------------|
| 400    | Invalid input, an unknown specialization or time zone, or a license file that is not a PDF |
| 401    | No `X-User-Id` header on a request that needs one                                       |
| 403    | Changing another doctor's profile or license file without the `ADMIN` role, a status without it, or an administrator registering |
| 404    | A doctor, or a registering user, that does not exist, or a doctor not yet approved      |
| 409    | Registering twice, or a license number another doctor has                               |
| 413    | A license file over 10 MB                                                               |
| 503    | sh-user-service or RustFS cannot be reached                                             |

## Data

- `specializations` is an enum table: `id` and `name`, filled by the `V1` migration. New specializations
  come with a new migration.
- `doctors` has a `status`: `PENDING`, `ACTIVE` or `INACTIVE`. Doctors who registered before approvals
  existed were made `ACTIVE` by the `V3` migration.
- `doctors` is keyed by `user_id`, the user's id in sh-user-service. It is not a database foreign key: the
  users table belongs to another service's schema, so the service checks the id with sh-user-service when
  the doctor registers.
- `doctor_specializations` and `doctor_days_off` hold a doctor's specializations and days off.

## License files

License files go to the RustFS bucket `doctor-licenses` (created on the first upload) as
`{userId}/license.pdf`, so a new file replaces the old one. The database keeps the link to the file in
`doctors.license_file_url`. The bucket is private: clients download the file through
`GET /api/v1/doctors/{userId}/license-file`.

## Calls to other services

The service calls these directly, not through the gateway:

- sh-user-service, `GET /internal/v1/users/{id}` for the name of a user who registers as a doctor,
- sh-user-service, `PUT /internal/v1/users/{id}/type` to make them a `DOCTOR`; it answers 409 for an
  administrator, such as one whose access token predates the role, and the caller gets 403,
- sh-notification-service, `POST /internal/v1/notifications` when an administrator changes a doctor's status.
  This one is best effort: if it fails, the status still changes.

Connection errors and 5xx responses are retried three times, after 100 ms, 200 ms and 400 ms (Spring
`RetryTemplate`). The calls go through a Resilience4j circuit breaker (Spring Cloud Circuit Breaker) that
opens when half of the last 20 calls failed; 4xx answers do not count as failures. When the calls fail or the
breaker is open, the client gets `503`. The settings are in `ResilienceConfig`.

### What this service expects from the gateway

- For the endpoints that need an access token, the gateway passes the user's id in the `X-User-Id` header
  and their roles in `X-User-Roles`. This service trusts those headers, so it must not be reachable except
  through the gateway.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database (see sh-user-service), RustFS, and
sh-user-service running.

RustFS runs from the compose file in `infra`, from the repository root:

```bash
docker compose -f infra/docker-compose.yml up -d
```

```bash
mvn spring-boot:run
```

| Variable                                  | Default                                   |
|-------------------------------------------|-------------------------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`           | `localhost`, `5439`, `smart_health`       |
| `DB_USERNAME`, `DB_PASSWORD`              | `postgres`, `postgres`                         |
| `USER_SERVICE_URL`                        | `http://localhost:8081`                   |
| `NOTIFICATION_SERVICE_URL`                | `http://localhost:8087`                   |
| `MINIO_URL`                               | `http://localhost:9000`                   |
| `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`    | `minioadmin`, `minioadmin`: what `infra/docker-compose.yml` gives RustFS, for a local RustFS only |
| `MINIO_BUCKET`                            | `doctor-licenses`                         |
| `GATEWAY_URL`                             | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tracing

Micrometer Tracing with Brave puts `[traceId-spanId]` on every log line, continues traces started by the
gateway and passes them on to sh-user-service. The conventions ask for Spring Cloud Sleuth, which does not
work with Spring Boot 3 or later; Micrometer Tracing is what replaced it.

## Tests

```bash
mvn test
```

The tests start PostgreSQL and RustFS in Docker with Testcontainers, so Docker must be running.
sh-user-service is replaced by a stub.
