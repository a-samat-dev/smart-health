# sh-user-service

Owns user accounts: sign-up, sign-in, token refresh, and creating, updating and deleting users. Spring Boot,
PostgreSQL (schema `user_service`, migrated by Flyway). Runs on port 8081.

## API

All requests come through sh-api-gateway, under `/user-service`: clients call `/user-service/api/v1/...`, and the
gateway passes the request on as `/api/v1/...`. Swagger UI: http://localhost:8080/swagger-ui.html (through the
gateway) or http://localhost:8081/swagger-ui.html.

| Method | Path                           | Access token | What it does                                         | Success |
|--------|--------------------------------|--------------|------------------------------------------------------|---------|
| POST   | `/api/v1/users`                | no           | Signs up: creates the account, with the phone number and date of birth, both required; `Location` points to it | 201 |
| GET    | `/api/v1/users/{id}`           | yes          | Your profile, or anyone's for an administrator       | 200     |
| PUT    | `/api/v1/users/{id}`           | yes          | Replaces the editable profile fields; the phone number and date of birth are required | 200 |
| DELETE | `/api/v1/users/{id}`           | yes          | Deletes the account, its sessions and its picture    | 204     |
| PUT    | `/api/v1/users/{id}/profile-picture` | yes    | Sets the picture: multipart, a JPEG, PNG or WebP of at most 5 MB in the `file` part | 200 |
| GET    | `/api/v1/users/{id}/profile-picture` | yes    | Any user's picture, for anyone signed in             | 200     |
| DELETE | `/api/v1/users/{id}/profile-picture` | yes    | Removes the picture                                  | 204     |
| POST   | `/api/v1/sessions`             | no           | Signs in with email and password; `Location` points to the new session | 201 |
| POST   | `/api/v1/sessions/{id}/tokens` | no           | Refreshes the session's tokens with its refresh token | 200    |
| DELETE | `/api/v1/sessions/{id}`        | yes          | Signs out of the session                             | 204     |
| GET    | `/api/v1/guardian-candidates?query=` | yes    | For patients under 18: adults with this exact email, or whose name starts with the query (3 characters or more); at most 20 | 200 |
| POST   | `/api/v1/guardianships`        | yes          | A patient under 18 asks an adult, `{"guardianId": ...}`, to be their guardian | 201 |
| GET    | `/api/v1/guardianships`        | yes          | Your guardians and dependents, requests not answered yet included | 200 |
| PATCH  | `/api/v1/guardianships/{id}`   | yes          | The guardian accepts, `{"status": "ACCEPTED"}`        | 200     |
| DELETE | `/api/v1/guardianships/{id}`   | yes          | The guardian declines or ends it; the dependent withdraws a request not answered yet | 204 |

Users reach their own account and end their own sessions. Administrators (the `ADMIN` role in `X-User-Roles`)
manage everyone's account: they can read, change and delete it, and set or remove its picture. Signing in
returns the user's id (`userId`) along with the session id.

Every user has `roles`. Users cannot change their roles themselves:

| Role           | Who has it                                                                       |
|----------------|----------------------------------------------------------------------------------|
| `PATIENT`      | Everyone who signs up: they book appointments, keep a medical history and rate doctors and clinics |
| `DOCTOR`       | Users who registered as a doctor with sh-doctor-service. A doctor can do everything a patient can, so `DOCTOR` takes the place of `PATIENT` |
| `CLINIC_ADMIN` | Users who manage a clinic in sh-clinic-service; whoever registers a clinic gets it. They manage their own clinics only |
| `ADMIN`        | Platform administrators, who manage everything: users, doctors, every clinic and its doctors, appointments and feedback |

So every user but an administrator holds `PATIENT` or `DOCTOR`, and maybe `CLINIC_ADMIN` too. Becoming a
doctor replaces `PATIENT`, and losing `DOCTOR` gives it back. Adding `PATIENT` to a doctor, or removing it from a
patient, changes nothing. An administrator holds no other role: they are not a patient, and the other
services refuse their bookings, feedback, doctor registration and clinics. Giving `PATIENT`, `DOCTOR` or
`CLINIC_ADMIN` to an administrator, or `ADMIN` to a doctor or clinic admin, is 409.

Administrators are the accounts whose email is in `ADMIN_EMAILS`. They get the role instead of `PATIENT` when
they sign up, or at startup if they already have an account, which then stops being a patient. An existing
account that is a doctor or a clinic admin is skipped at startup, with a warning in the log. The profile still
has `type`, `DOCTOR` for doctors and `CLIENT` for everyone else, for clients that read it. Access tokens carry
the roles in a `roles` claim.

### Names

This service owns users' names. Other services keep only user ids and ask for names when they show them, many at
once through `GET /internal/v1/users?ids=`. sh-doctor-service is the exception: it keeps doctors' names so they
can be searched, and when a doctor changes their name here, this service sends it to
`PUT /internal/v1/doctors/{userId}/name`. That call is best effort: the rename succeeds while sh-doctor-service
is down, and the doctor's profile keeps the old name until the next rename.

### Phone number and date of birth

Signing up and saving the profile both require a phone number and a date of birth, which tells whether the
patient is under 18. The columns stay nullable, so accounts made before they were required keep working; the
apps ask those users to add both, and their next profile save must include them.

### Patients under 18 and their guardians

The profile has `minor`: true when the date of birth says the user is under 18 (false for an older account
without one).
Such a patient cannot book or reschedule appointments, nor become a doctor or a clinic admin. They find an adult
and ask them to be their guardian; once the adult accepts, the adult is the guardian and the patient their
dependent. A guardian books the dependent's appointments, sees their medical history and gets a copy of their
medical record notifications; the dependent sees their own history and notifications and can cancel their own
appointments. Only the guardian can end a guardianship. A dependent has at most 2 guardians, requests included,
and a guardian at most 10 dependents; going past either is 409. A dependent cannot change their date of birth,
and nor can anyone with a guardian become a doctor or clinic admin (403).

The other person is told about a new request, an accepted one and an ended guardianship through
sh-notification-service, best effort: a request still succeeds while that service is down.

### Internal endpoints

Other services call these directly. The gateway refuses `/user-service/internal/**`, so clients cannot
reach them, and they are left out of Swagger.

| Method | Path                           | Called by                     | What it does                          | Success |
|--------|--------------------------------|-------------------------------|---------------------------------------|---------|
| GET    | `/internal/v1/users/{id}`      | sh-doctor-service, sh-appointment-service | Any user's profile, for their name | 200 |
| GET    | `/internal/v1/users?ids=`      | sh-appointment-service, sh-feedback-service | Up to 200 users' profiles at once, in any order, leaving out unknown ids, for a page's names | 200 |
| PUT    | `/internal/v1/users/{id}/type` | sh-doctor-service             | Sets the type, as `{"type": "DOCTOR"}`, which gives the `DOCTOR` role | 200 |
| POST   | `/internal/v1/users/{id}/roles` | sh-clinic-service            | Adds a role, as `{"role": "CLINIC_ADMIN"}`; adding one the user has changes nothing; 409 when it would make an administrator anything else | 200 |
| DELETE | `/internal/v1/users/{id}/roles/{role}` | –                     | Removes a role; a user left without `DOCTOR` or `ADMIN` is a `PATIENT` again | 200 |
| GET    | `/internal/v1/users/{id}/guardians` | sh-appointment-service, sh-notification-service | The user's accepted guardians; empty for anyone who is not a dependent | 200 |

Errors have one shape: `{"timestamp", "status", "error", "message", "path", "details"}`, where `details`
lists rejected fields. The statuses:

| Status | When                                                                          |
|--------|-------------------------------------------------------------------------------|
| 400    | Invalid input, or a profile picture that is not a JPEG, PNG or WebP image                                                                |
| 401    | Wrong email or password, an invalid or expired refresh token, or no `X-User-Id` |
| 403    | Another user's account, unless you are an administrator, or another user's session; a guardianship you are not part of; making a patient under 18 or a dependent a doctor or clinic admin |
| 404    | A user, session or profile picture that does not exist                                         |
| 409    | An email that is already taken, a role an administrator cannot combine with, asking the same guardian twice, or going past 2 guardians or 10 dependents |

## Sessions and tokens

Signing in creates a session, which holds two tokens:

- **Access token**: a JWT signed with RS256, valid for 1 hour. The subject is the user id, the issuer is
  `sh-user-service`, and the `kid` header names the key that signed it.
- **Refresh token**: a random string valid for 7 days. Refreshing replaces both tokens but keeps the
  session id, and the refresh token sent stops working. The database keeps only a SHA-256 hash of it.

The public key is published as a JSON Web Key Set at `GET /.well-known/jwks.json`. Anyone verifying access
tokens fetches it from there, so the private key never leaves this service. The gateway calls this endpoint
directly, not through its routes, and it is not listed in Swagger.

### Signing key

Generate a private key and point `JWT_PRIVATE_KEY_LOCATION` at it:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
```

```bash
JWT_PRIVATE_KEY_LOCATION=file:./jwt-private.pem mvn spring-boot:run
```

Without it, the service generates a temporary key at startup and logs a warning. That is fine for a single
local instance. After a restart, the old access tokens stop working once the gateway fetches the new key,
and clients get new ones with their refresh token. It is not fine for production, where several instances
must sign with the same key.

### What this service expects from the gateway

- For the endpoints that need an access token, the gateway passes the user's id in the `X-User-Id` header and
  their roles in `X-User-Roles`. This service trusts those headers, so it must not be reachable except through
  the gateway.

## Running

You need Java 21, Maven, and PostgreSQL with a `smart_health` database:

```bash
psql -h localhost -p 5439 -U postgres -c "CREATE DATABASE smart_health"
```

```bash
mvn spring-boot:run
```

| Variable                                                   | Default                                  |
|------------------------------------------------------------|------------------------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`                            | `localhost`, `5439`, `smart_health`      |
| `DB_USERNAME`, `DB_PASSWORD`                               | `postgres`, `postgres`                        |
| `MINIO_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET` | `http://localhost:9000`, `minioadmin`, `minioadmin`, `user-profile-pictures`; where profile pictures are kept |
| `JWT_PRIVATE_KEY_LOCATION`                                 | empty: a temporary key is generated (see above) |
| `ADMIN_EMAILS`                                             | empty; comma-separated emails of the platform administrators |
| `GATEWAY_URL`                                              | `http://localhost:8080`, the server Swagger UI sends requests to |
| `NOTIFICATION_SERVICE_URL`                                 | `http://localhost:8087`, told about guardian requests |
| `DOCTOR_SERVICE_URL`                                       | `http://localhost:8082`, told when a doctor renames their account |

## Tracing

Micrometer Tracing with Brave puts `[traceId-spanId]` on every log line and continues traces started by
the gateway. The conventions ask for Spring Cloud Sleuth, which does not work with Spring Boot 3 or later;
Micrometer Tracing is what replaced it.

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers, so Docker must be running.
