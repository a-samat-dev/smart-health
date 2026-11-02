# Smart Health

Each folder here is a separate system with its own build, configuration and README:

| System                                           | Port | What it does                                                            |
|--------------------------------------------------|------|-------------------------------------------------------------------------|
| [sh-api-gateway](sh-api-gateway)                 | 8080 | Checks access tokens and routes requests to the services                |
| [sh-user-service](sh-user-service)               | 8081 | Sign-up, sign-in, token refresh and user accounts, clients and doctors  |
| [sh-doctor-service](sh-doctor-service)           | 8082 | Doctor profiles: license, specializations, address, working hours       |
| [sh-appointment-service](sh-appointment-service) | 8083 | Doctors' slots, and booking and listing appointments                    |
| [sh-feedback-service](sh-feedback-service)     | 8084 | Feedback users leave about doctors; a doctor's feedback is public       |
| [sh-medical-record-service](sh-medical-record-service) | 8085 | A medical record for each visit: the doctor's recommendation, blood tests and other documents |
| [sh-web-app](sh-web-app)                         | 5173 | React app: accounts, doctor registration, booking, appointment calendar, medical history |
| [sh-mobile-app](sh-mobile-app)                   | –    | Flutter app for iOS and Android with the same features as sh-web-app      |

```
browser, mobile app ──► sh-api-gateway ──┬──► sh-user-service ────────► PostgreSQL (schema user_service)
                                         ├──► sh-doctor-service ──────► PostgreSQL (schema doctor_service), MinIO
                                         │        └─► sh-user-service
                                         ├──► sh-appointment-service ─► PostgreSQL (schema appointment_service)
                                         │        ├─► sh-doctor-service
                                         │        └─► sh-user-service
                                         ├──► sh-feedback-service ────► PostgreSQL (schema feedback_service)
                                         │        ├─► sh-doctor-service
                                         │        └─► sh-user-service
                                         └──► sh-medical-record-service ─► PostgreSQL (schema medical_record_service), MinIO
                                                  └─► sh-appointment-service
```

Each service owns its schema; no service reads another's tables. The services call each other directly over
HTTP, with retries and circuit breakers. sh-user-service's `/internal/**` endpoints are only for them: the
gateway refuses those paths.

Clients reach each service through the gateway under the service's name: `/user-service/**`,
`/doctor-service/**`, `/appointment-service/**`, `/feedback-service/**` and `/medical-record-service/**`. The gateway removes the name, so the services' own paths,
which their READMEs list, start with `/api/v1`.

The services share no secrets. sh-user-service signs access tokens with its RSA private key and
publishes the public key at `/.well-known/jwks.json`. sh-api-gateway verifies tokens with the keys it
fetches from there.

## Running everything locally

You need PostgreSQL with a `smart_health` database on port 5436, and MinIO on port 9000, which
`infra/docker-compose.yml` starts:

```bash
docker compose -f infra/docker-compose.yml up -d
```

The MinIO console is at http://localhost:9001 (`minioadmin` / `minioadmin`). Then start sh-user-service,
sh-doctor-service, sh-appointment-service, sh-feedback-service, sh-medical-record-service, then sh-api-gateway, then sh-web-app, each as its README
describes, and open http://localhost:5173. For the mobile app, see
[sh-mobile-app](sh-mobile-app/README.md).
