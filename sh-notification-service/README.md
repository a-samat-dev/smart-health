# sh-notification-service

Keeps what the other services tell a user, such as a clinic inviting a doctor, an invitation being accepted, or
an administrator approving a doctor's profile. The apps show them under the bell. Spring Boot, PostgreSQL (schema
`notification_service`, migrated by Flyway). Runs on port 8087; clients reach it through sh-api-gateway under
`/notification-service`, and every request needs an access token.

## Data

| Table           | Columns                                                                                    |
|-----------------|--------------------------------------------------------------------------------------------|
| `notifications` | `id`, `user_id`, `type` (such as `CLINIC_INVITATION`), `title`, `message`, `link` (a web app path to open, or null), `read_at` (null while unread), `created_at` |

## API

| Method | Path                                          | What it does                                                   | Success |
|--------|-----------------------------------------------|----------------------------------------------------------------|---------|
| GET    | `/api/v1/notifications?unread&page&size`      | Your notifications, newest first; `unread=true` only the unread ones. The page also has `unreadCount` | 200 |
| PATCH  | `/api/v1/notifications/{id}`                  | `{"read": true \| false}` marks one read or unread              | 200     |
| PATCH  | `/api/v1/notifications`                       | `{"read": true}` marks all of yours read                        | 204     |

A notification has `id`, `type`, `title`, `message`, `link`, `read` and `createdAt`. Users see only
their own: someone else's is 404.

For other services only (the gateway refuses `/internal/**`):

| Method | Path                         | What it does                                                         | Success |
|--------|------------------------------|----------------------------------------------------------------------|---------|
| POST   | `/internal/v1/notifications` | `{"userId", "type", "title", "message", "link"}` adds one for the user | 201     |

The senders today are sh-clinic-service (requests, decisions, hours, departures, clinic approval) and
sh-doctor-service (doctor approval and deactivation). They send best effort: a notification that cannot be sent
does not undo the change it is about.

## Running

You need Java 21, Maven and PostgreSQL with a `smart_health` database. It calls no other service.

```bash
mvn spring-boot:run
```

| Variable      | Default                 |
|---------------|-------------------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5436`, `smart_health`, `postgres`, empty |
| `GATEWAY_URL` | `http://localhost:8080`, the server Swagger UI sends requests to |

## Tests

```bash
mvn test
```

The tests start PostgreSQL in Docker with Testcontainers.
