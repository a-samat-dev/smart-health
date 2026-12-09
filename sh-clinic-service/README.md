# sh-clinic-service

Owns clinics: their profiles, the users who manage them (clinic admins), the doctors who work at them with their
hours there, and the requests that bring a doctor and a clinic together. Spring Boot, PostgreSQL (schema
`clinic_service`, migrated by Flyway). Runs on port 8086; clients reach it through sh-api-gateway under
`/clinic-service`, and every request needs an access token.

A doctor can work at several clinics, each with its own hours and days off, as well as at their own practice.
Patients pick the place when they book; sh-appointment-service asks this service for the doctor's hours there.

## Data

| Table                    | Columns                                                                                  |
|--------------------------|------------------------------------------------------------------------------------------|
| `clinics`                | `id`, `name`, `description`, address (`country`, `city`, `street`, `house_number`), `contact_email`, `contact_phone`, `website`, `time_zone`, `status` (`PENDING`, `ACTIVE`, `INACTIVE`), `created_at`, `updated_at` |
| `clinic_admins`          | `clinic_id`, `user_id`                                                                   |
| `clinic_doctors`         | `id`, `clinic_id`, `doctor_id` (unique per clinic), `work_start`, `work_end`, `created_at`, `updated_at` |
| `clinic_doctor_days_off` | `clinic_doctor_id`, `day_of_week`                                                        |
| `membership_requests`    | `id`, `clinic_id`, `doctor_id`, `direction` (`INVITATION`, `APPLICATION`), `status` (`PENDING`, `ACCEPTED`, `DECLINED`, `CANCELLED`), `message`, `created_by`, `created_at`, `decided_at` |

Doctors' names and specializations belong to sh-doctor-service: a clinic's doctors and its requests are shown
with them, looked up in one call per list, and a renamed doctor shows their new name. While sh-doctor-service
cannot be reached, the names are null and a clinic's doctors are listed without them. At most one request per
doctor and clinic is pending at a time.

## API

| Method | Path                                              | What it does                                                    | Success |
|--------|---------------------------------------------------|-----------------------------------------------------------------|---------|
| POST   | `/api/v1/clinics`                                 | Registers a clinic; it waits for an administrator's approval    | 201     |
| GET    | `/api/v1/clinics?name&country&city&status&managed&page&size` | Active clinics by name and place; `managed=true` lists the ones you manage, in any status; `status` is for administrators | 200 |
| GET    | `/api/v1/clinics/{id}`                            | A clinic                                                        | 200     |
| PUT    | `/api/v1/clinics/{id}`                            | Its clinic admins or an administrator: changes the profile      | 200     |
| PUT    | `/api/v1/clinics/{id}/status`                     | Administrator: `{"status": "ACTIVE" \| "INACTIVE"}`             | 200     |
| GET    | `/api/v1/clinics/{id}/doctors`                    | The clinic's doctors with their hours there                     | 200     |
| PUT    | `/api/v1/clinics/{clinicId}/doctors/{doctorId}`   | The doctor, a clinic admin or an administrator: `{"workingHours": {"start", "end"}, "daysOff"}` | 200 |
| DELETE | `/api/v1/clinics/{clinicId}/doctors/{doctorId}`   | A clinic admin or an administrator removes the doctor, or the doctor leaves | 204 |
| GET    | `/api/v1/doctors/{doctorId}/clinics`              | The clinics a doctor works at, with their hours at each         | 200     |
| POST   | `/api/v1/membership-requests`                     | `{"clinicId", "doctorId", "message"}`: an invitation when a clinic admin or an administrator sends it, an application when the doctor does | 201 |
| GET    | `/api/v1/membership-requests?clinicId\|doctorId&status&page&size` | A clinic's requests (its admins) or a doctor's (the doctor), newest first; administrators see any | 200 |
| PUT    | `/api/v1/membership-requests/{id}`                | `{"status"}`: the asked side `ACCEPTED` or `DECLINED`, the asking side `CANCELLED` | 200 |

For other services only (the gateway refuses `/internal/**`):

| Method | Path                                                 | What it does                                           |
|--------|------------------------------------------------------|--------------------------------------------------------|
| GET    | `/internal/v1/clinics/{id}`                          | The clinic's name, status, address and admins           |
| GET    | `/internal/v1/clinics?ids=`                          | Up to 200 clinics' names, statuses and admins at once, leaving out unknown ids |
| GET    | `/internal/v1/clinics/{clinicId}/doctors/{doctorId}` | The doctor's hours, days off and time zone at the clinic; 404 if they do not work there |

### Who can do what

- **Registering**: anyone signed in except administrators, who get 403. The clinic starts `PENDING`, and its
  creator becomes its first admin and gets the `CLINIC_ADMIN` role in sh-user-service.
- **Seeing**: an active clinic, everyone; a pending or inactive one, only its admins and administrators.
- **Activation requests**: administrators (the `ADMIN` role) list the clinics waiting for them with
  `GET /api/v1/clinics?status=PENDING`, and decide with `PUT /api/v1/clinics/{id}/status`: `ACTIVE` activates
  the clinic, `INACTIVE` rejects it. Later they deactivate (`INACTIVE`) or reactivate (`ACTIVE`) it the same way.
  The clinic's admins are notified: `CLINIC_APPROVED`, `CLINIC_REJECTED` or `CLINIC_DEACTIVATED`. Anyone else
  gets 403, and `PENDING` cannot be set (400).
- **Clinic admins manage their own clinics only**: the profile, the doctors and their hours there, invitations
  and requests. Acting on another clinic is 403.
- **Administrators manage every clinic**: everything a clinic's admins can do, for any clinic, without being
  one of its admins. They invite doctors and answer requests on the clinic's side. They are not patients, so
  they cannot register a clinic of their own.
- **Doctors**: a clinic's admins invite active doctors, and doctors ask to join active clinics. Accepting copies
  the doctor's usual hours and days off; the doctor or the clinic's admins change them afterwards. Either side
  ends the membership.
- **Notifications**: each request, decision, change of hours and departure notifies the other side through
  sh-notification-service.

| Status | When                                                                                   |
|--------|----------------------------------------------------------------------------------------|
| 400    | Invalid input, or a clinic or doctor that is not active                                 |
| 401    | No `X-User-Id` header                                                                  |
| 403    | Acting on a clinic you do not manage, unless you are an administrator, or on another doctor's behalf; an administrator registering a clinic; anyone else changing a status |
| 404    | An unknown or hidden clinic, doctor, membership or request                              |
| 409    | The doctor already works there, a request is already pending, or it was decided meanwhile |
| 503    | sh-user-service or sh-doctor-service cannot be reached                                 |

## Calls to other services

Each call goes directly to the service rather than through the gateway. Connection errors and 5xx answers are
retried three times with backoff (100 ms, 200 ms, 400 ms), behind a circuit breaker.

- sh-user-service, `POST /internal/v1/users/{id}/roles`: gives a clinic's creator the `CLINIC_ADMIN` role. It
  answers 409 for an administrator, such as one whose access token predates the role, and the creator gets 403.
- sh-doctor-service, `GET /api/v1/doctors/{id}`: checks that a doctor is active and copies their usual hours,
  which the clinic can change for itself.
- sh-doctor-service, `GET /internal/v1/doctors?ids=`: the names and specializations of the doctors in a list.
  Best effort: while it fails, the names are null.
- sh-notification-service, `POST /internal/v1/notifications`: best effort. A notification that cannot be sent is
  logged, and the change it is about still happens.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database, and sh-user-service, sh-doctor-service and
sh-notification-service running.

```bash
mvn spring-boot:run
```

| Variable                   | Default                 |
|----------------------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5439`, `smart_health`, `postgres`, `postgres` |
| `USER_SERVICE_URL`         | `http://localhost:8081` |
| `DOCTOR_SERVICE_URL`       | `http://localhost:8082` |
| `NOTIFICATION_SERVICE_URL` | `http://localhost:8087` |
| `GATEWAY_URL`              | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers and stand in for the other services with a stub.
