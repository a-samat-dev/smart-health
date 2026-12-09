# sh-appointment-service

Owns appointments: doctors' free slots, and booking, listing, rescheduling and cancelling appointments.
Spring Boot, PostgreSQL (schema `appointment_service`, migrated by Flyway). Runs on port 8083.

## API

All requests come through sh-api-gateway, under `/appointment-service`: clients call
`/appointment-service/api/v1/...`, and the gateway passes the request on as `/api/v1/...`. It checks the access
token. Swagger UI:
http://localhost:8080/swagger-ui.html (through the gateway) or http://localhost:8083/swagger-ui.html.

| Method | Path                                      | What it does                                                 | Success |
|--------|-------------------------------------------|--------------------------------------------------------------|---------|
| GET    | `/api/v1/slots?doctorId=&clinicId=&from=&to=` | A doctor's upcoming slots in a period at their practice, or at a clinic, and whether each is free | 200 |
| POST   | `/api/v1/appointments`                    | Books a free slot; `Location` points to the appointment      | 201     |
| GET    | `/api/v1/appointments`                    | One page of your appointments (see below)                    | 200     |
| GET    | `/api/v1/appointments/{id}`               | One of your appointments, or any for an administrator        | 200     |
| GET    | `/api/v1/appointments/{id}/history`       | Every change to it, oldest first (see below)                 | 200     |
| PUT    | `/api/v1/appointments/{id}`               | Moves it to another free slot of the same doctor, and replaces the notes; only a booked one before it starts | 200 |
| DELETE | `/api/v1/appointments/{id}`               | Cancels it, which frees the slot; only a booked one before it starts | 204     |

An appointment belongs to its patient, who booked it, and its doctor: both can see, reschedule and cancel
it. Administrators (the `ADMIN` role in `X-User-Roles`) manage every appointment, so they can too, and so can the
patient's guardians. Nobody else can.

Patients under 18 (`minor` in sh-user-service) cannot book or reschedule; they can only cancel. A guardian books
for them with `patientId`, the dependent's id, in the booking, which makes the dependent the appointment's
patient, and lists their appointments with `?patientId=`. Anyone who is not one of the patient's accepted
guardians gets 403.

### Status and history

Every appointment has a `status`:

| Status                 | Meaning                                                                    |
|------------------------|----------------------------------------------------------------------------|
| `RESERVED`             | Holds a slot before it is confirmed. Booking confirms at once, so nothing sets it yet |
| `BOOKED`               | Booked and still to come, or taking place; what booking sets              |
| `CANCELLED_BY_PATIENT` | Cancelled by the patient, a guardian or an administrator                  |
| `CANCELLED_BY_DOCTOR`  | Cancelled by the appointment's doctor                                     |
| `COMPLETED`            | The visit took place. Every appointment booked before statuses existed has it |

`DELETE` cancels rather than deletes: the appointment stays, with its status, and frees its slot. Only `RESERVED`
and `BOOKED` appointments can be moved or cancelled. sh-dummy-appointment-recommender moves a `BOOKED` appointment to `COMPLETED` once its visit has a recommendation.

Each change is kept in the `appointment_history` table: booking (`CREATED`), `RESCHEDULED`, `CANCELLED`,
`RECOMMENDATION_ADDED` and, for appointments that existed before, `MIGRATED`. Each row holds who made the
change (`changedBy`, null for the system) and the appointment's status, times and notes after it. The
row before it holds the state before. `GET /api/v1/appointments/{id}/history` returns them to whoever may see the
appointment.

### Recommendations

sh-dummy-appointment-recommender writes advice for the patient for booked appointments that started in the last
hour. The advice belongs to the visit's medical record, so sh-medical-record-service keeps it, as
`visitRecommendation`; appointments have no recommendation of their own. As a temporary shortcut, that job then
completes the appointment straight in this service's schema: it sets `status` to `COMPLETED` and adds a
`RECOMMENDATION_ADDED` history row. Change the schema with that job in mind: its tests run its SQL against these
migrations.

### Slots

A doctor works at their own practice and at the clinics that took them on, each with its own hours. Without
`clinicId` the slots come from the doctor's hours in sh-doctor-service; with it, from their hours at that
clinic in sh-clinic-service, in the clinic's time zone. Either way, hours such as 09:00 to 17:00 in Asia/Almaty
are cut into 30-minute slots (`APPOINTMENT_SLOT_DURATION`). Days off have none. `GET /api/v1/slots` takes `from` and
`to` as instants, such as `2026-11-02T00:00:00Z`, at most 31 days apart, and returns the slots between them
that have not started:

```json
[{"startTime": "2026-11-02T04:00:00Z", "endTime": "2026-11-02T04:30:00Z", "available": true}]
```

A slot is unavailable when the doctor has an appointment then, wherever it is, including one they booked with
another doctor as a patient.

### Booking

```json
{"doctorId": "…", "clinicId": "…", "specializationId": 3, "startTime": "2026-11-02T04:00:00Z", "notes": "Headache for a week"}
```

`clinicId` is optional: left out, the visit is at the doctor's own practice. With it, the doctor must work at
that clinic and the clinic must be active.
Moving an appointment keeps it at the same place. The start must be one of the doctor's slots there, in the
future, and the specialization one of theirs. Neither
the doctor nor the patient may have another appointment then. A unique index on the doctor and the start
time stops two bookings of the same slot that race each other. The appointment keeps only ids. The names of the doctor, the patient, the specialization and the clinic belong to
the services that own them; a page of appointments looks them up with one call to each (see below), so a renamed
doctor or clinic shows the new name. While a service cannot be reached its names are null, and the appointments are
still listed.

Booking needs the `PATIENT` role. An account is a patient or a doctor, chosen at sign-up, so doctors do not book,
not even with other doctors. Anyone else gets 403, administrators among them: they are not patients, so with no
bookings of their own they have no visits and no medical records either. Doctors still see, reschedule and cancel
the appointments booked with them.

### Listing

`GET /api/v1/appointments` lists the appointments you booked and, if you are a doctor, those booked with
you. The query parameters:

| Parameter        | What it does                                                                     |
|------------------|----------------------------------------------------------------------------------|
| `size`           | Appointments per page, 1 to 100; 20 by default                                   |
| `cursor`         | `nextCursor` of the previous page; left out for the first page                   |
| `sort`           | `createdAt` (when it was booked) or `startTime`, then `asc` or `desc`; `createdAt,desc` by default |
| `specialization` | Searches: only appointments whose specialization's name, from sh-doctor-service, contains the text, ignoring case, such as `cardio` |
| `from`, `to`     | Filters by date: only appointments that start at or after `from` and before `to` (instants) |
| `patientId`      | Only that patient's appointments: yours, or a dependent's if you are their guardian |
| `status`         | Only appointments with that status, such as `BOOKED`; cancelled ones are listed unless you filter them out |

```json
{"items": [{"id": "…", "doctorName": "…", "clientName": "…", "clinicId": null, "clinicName": null,
            "specializationName": "Cardiologist",
            "startTime": "…", "endTime": "…", "notes": "…", "createdAt": "…"}],
 "nextCursor": "Y3JlYXRlZEF0LGRlc2N8…"}
```

Pages are cut with a cursor rather than an offset. The cursor holds the last item's value of the sort
property (its creation time, `created_at`, by default) and its id, which breaks ties; the next page starts
after that item. Appointments booked in the meantime therefore do not shift pages or repeat items. A cursor
only works with the sort it was made for. `nextCursor` is `null` on the last page.

### Errors

Errors have one shape: `{"timestamp", "status", "error", "message", "path", "details"}`, where `details`
lists rejected fields.

| Status | When                                                                                      |
|--------|-------------------------------------------------------------------------------------------|
| 400    | Changing or cancelling an appointment that is cancelled or completed, invalid input, a time that is not a future slot of the doctor, a clinic the doctor does not work at or that is not taking appointments, a specialization the doctor does not offer, an appointment with yourself, an invalid cursor, or changing or cancelling a visit that has started (it is part of the patient's medical history) |
| 401    | No `X-User-Id` header                                                                     |
| 403    | Another user's appointment, unless you are an administrator or the patient's guardian; booking without the `PATIENT` or `DOCTOR` role; a patient under 18 booking or rescheduling; booking for or listing someone who is not your dependent |
| 404    | An appointment, doctor or user that does not exist                                       |
| 409    | A slot that is taken, or a patient who has another appointment then                      |
| 503    | sh-doctor-service, sh-clinic-service or sh-user-service cannot be reached                 |

## Calls to other services

The service calls these directly, not through the gateway:

- sh-doctor-service, `GET /api/v1/doctors/{userId}`, for a doctor's working hours, days off, time zone and
  specializations,
- sh-clinic-service, `GET /internal/v1/clinics/{clinicId}/doctors/{doctorId}`, for the doctor's hours, days off
  and time zone at a clinic, and whether the clinic is active,
- sh-user-service, `GET /internal/v1/users/{id}`, for whether the patient is under 18, and
  `GET /internal/v1/users/{id}/guardians` to tell whether the caller is the patient's guardian.

To show a page of appointments with names, one call to each, best effort (names are null while one fails):

- sh-user-service, `GET /internal/v1/users?ids=`, for the patients' names,
- sh-doctor-service, `GET /internal/v1/doctors?ids=`, for the doctors' names,
- sh-doctor-service, `GET /api/v1/specializations`, for the specializations' names, kept once read; the
  `specialization` search needs it, and answers 503 while it cannot be read,
- sh-clinic-service, `GET /internal/v1/clinics?ids=`, for the clinics' names.

Connection errors and 5xx responses are retried three times, after 100 ms, 200 ms and 400 ms (Spring
`RetryTemplate`). Each service has its own Resilience4j circuit breaker (Spring Cloud Circuit Breaker) that
opens when half of the last 20 calls failed; 4xx answers do not count as failures. When the calls fail or a
breaker is open, the client gets `503`. The settings are in `ResilienceConfig`.

### What this service expects from the gateway

- The gateway passes the user's id in the `X-User-Id` header, and their roles in `X-User-Roles`. This service
  trusts those headers, so it must not be reachable except through the gateway. sh-medical-record-service is the one exception: it calls
  `GET /api/v1/appointments/{id}` directly, with the caller's id in that header.

## Running

You need Java 21, Maven, PostgreSQL with a `smart_health` database (see sh-user-service), and
sh-user-service, sh-doctor-service and sh-clinic-service running.

```bash
mvn spring-boot:run
```

| Variable                        | Default                                                     |
|---------------------------------|-------------------------------------------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | `localhost`, `5439`, `smart_health`                         |
| `DB_USERNAME`, `DB_PASSWORD`    | `postgres`, `postgres`                                           |
| `USER_SERVICE_URL`              | `http://localhost:8081`                                     |
| `DOCTOR_SERVICE_URL`            | `http://localhost:8082`                                     |
| `CLINIC_SERVICE_URL`            | `http://localhost:8086`                                     |
| `APPOINTMENT_SLOT_DURATION`     | `30m`                                                       |
| `GATEWAY_URL`                   | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tracing

Micrometer Tracing with Brave puts `[traceId-spanId]` on every log line, continues traces started by the
gateway and passes them on to the services it calls. The conventions ask for Spring Cloud Sleuth, which
does not work with Spring Boot 3 or later; Micrometer Tracing is what replaced it.

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers, so Docker must be running. sh-doctor-service and
sh-user-service are replaced by a stub.
