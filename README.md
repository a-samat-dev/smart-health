# Smart Health

Each folder here is a separate system with its own build, configuration and README:

| System                                           | Port | What it does                                                            |
|--------------------------------------------------|------|-------------------------------------------------------------------------|
| [sh-api-gateway](sh-api-gateway)                 | 8080 | Checks access tokens and routes requests to the services                |
| [sh-user-service](sh-user-service)               | 8081 | Sign-up, sign-in, token refresh, user accounts and their roles: doctor, clinic admin, administrator |
| [sh-doctor-service](sh-doctor-service)           | 8082 | Doctor profiles: license, specializations, address, working hours, approval |
| [sh-appointment-service](sh-appointment-service) | 8083 | Doctors' slots at their practice and at clinics, and booking and listing appointments |
| [sh-feedback-service](sh-feedback-service)     | 8084 | Ratings (0 to 5 stars) and reviews of doctors and clinics; public         |
| [sh-medical-record-service](sh-medical-record-service) | 8085 | A medical record for each visit: the doctor's recommendation, blood tests and other documents |
| [sh-clinic-service](sh-clinic-service)           | 8086 | Clinic profiles and admins, their doctors with hours there, invitations and requests to join |
| [sh-notification-service](sh-notification-service) | 8087 | Notifications the services send users, such as an invitation or an approval |
| [sh-web-app](sh-web-app)                         | 5173 | React app: accounts, doctors, clinics, booking, appointment calendar, medical history, reviews, notifications, administration |
| [sh-mobile-app](sh-mobile-app)                   | –    | Flutter app for iOS and Android with the same features as sh-web-app      |

```
browser, mobile app ──► sh-api-gateway ──┬──► sh-user-service ────────► PostgreSQL (schema user_service)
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
                                         │        └─► sh-appointment-service
                                         └──► sh-notification-service ─► PostgreSQL (schema notification_service)
```

Each service owns its schema; no service reads another's tables. The services call each other directly over
HTTP, with retries and circuit breakers. The services' `/internal/**` endpoints are only for each other: the
gateway refuses those paths.

Clients reach each service through the gateway under the service's name: `/user-service/**`,
`/doctor-service/**`, `/appointment-service/**`, `/feedback-service/**`, `/medical-record-service/**`,
`/clinic-service/**` and `/notification-service/**`. The gateway removes the name, so the services' own paths,
which their READMEs list, start with `/api/v1`. It passes the signed-in user's id and roles on in the
`X-User-Id` and `X-User-Roles` headers.

## Roles

Anyone can sign up as a patient. Registering as a doctor gives the `DOCTOR` role, and registering a clinic the
`CLINIC_ADMIN` role. New doctors and clinics wait for an administrator to approve them before patients see them.
Administrators have the `ADMIN` role: sh-user-service gives it to the emails in `ADMIN_EMAILS`. The administrator
page lists the activation requests, the clinics and doctors waiting, to activate or reject, and deactivates and
reactivates them later. Administrators only administer: they hold no other role, and the services refuse their
bookings, feedback, doctor registration and clinics.

The services share no secrets. sh-user-service signs access tokens with its RSA private key and
publishes the public key at `/.well-known/jwks.json`. sh-api-gateway verifies tokens with the keys it
fetches from there.

## Running everything locally

You need PostgreSQL with a `smart_health` database on port 5436, and RustFS, an S3-compatible store,
on port 9000, which `infra/docker-compose.yml` starts:

```bash
docker compose -f infra/docker-compose.yml up -d
```

The RustFS console is at http://localhost:9001/rustfs/console/ (`minioadmin` / `minioadmin`). Then start
sh-notification-service and sh-user-service, then sh-doctor-service, sh-clinic-service, sh-appointment-service,
sh-feedback-service and sh-medical-record-service, then sh-api-gateway, then sh-web-app, each as its README
describes, and open http://localhost:5173. Set `ADMIN_EMAILS` for sh-user-service to the email of the account
that should approve doctors and clinics. For the mobile app, see
[sh-mobile-app](sh-mobile-app/README.md).
