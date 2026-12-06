# Honey Shop – Backend

REST API for a small honey e-shop: product catalogue, carts, orders, contact form, and email notifications.

**Stack:** Java 17 · Spring Boot 3.4 · Spring Security · PostgreSQL · Flyway · MapStruct/Lombok · Maven

## Quick start (local)

Prerequisites: JDK 17, Maven, PostgreSQL.

```bash
createdb honey_dev                                  # local database
mvn spring-boot:run -Dspring-boot.run.profiles=dev  # Flyway creates the schema on startup
curl localhost:8081/actuator/health                 # {"status":"UP",...}
```

The `dev` profile uses `jdbc:postgresql://localhost:5432/honey_dev` (`postgres`/`postgres`), prints SQL, and sends
mail to `localhost:1025`. To see emails locally run a mail catcher, e.g. [MailHog](https://github.com/mailhog/MailHog)
(`brew install mailhog && mailhog`, UI at http://localhost:8025).

Dev admin login (for reading orders): `admin` / `dev-admin`.

No PostgreSQL? Use `-Dspring-boot.run.profiles=local` (H2 in memory, schema from Hibernate, sample data loaded,
Flyway disabled). Set `ADMIN_PASSWORD` to use `/h2-console` and the admin endpoints.

## Profiles

| Profile | Purpose | Database | Notes |
|---|---|---|---|
| *(base)* `application.yml` | Shared defaults, always loaded | from env: `DB_URL`, `DB_USER`, `DB_PASSWORD` | |
| `dev` | Local Postgres | `honey_dev` | SQL logging, local mail, dev admin password |
| `local` | No Postgres needed | H2 in-memory | Flyway off, sample data |
| `prod` | Production | from env | Graceful shutdown, no error details, required env vars (below) |

A profile file overrides the base file for the keys it defines.

## Configuration (environment variables)

Copy `.env.example` to `.env` and fill it in. **Never commit `.env`** (it is git-ignored).

| Variable | Required in prod | Description |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | yes | PostgreSQL connection, e.g. `jdbc:postgresql://host:5432/honey_shop` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | yes | SMTP server (STARTTLS, default port 587) |
| `MAIL_FROM_EMAIL` | yes | Sender address on all emails |
| `ADMIN_NOTIFICATION_EMAIL` | no | Inbox for new-order and contact-form notifications (defaults to `MAIL_FROM_EMAIL`) |
| `CORS_ALLOWED_ORIGINS` | yes | Comma-separated frontend origins, e.g. `https://www.example.com` |
| `ADMIN_PASSWORD` | yes | Password for the admin login. Plain text or a `{bcrypt}…` hash. If empty, admin endpoints are locked |
| `ADMIN_USERNAME` | no | Defaults to `admin` |
| `PORT` | no | Defaults to `8081` |
| `FLYWAY_BASELINE_ON_MIGRATE` | no | `true` once, only to adopt an existing non-empty DB with no Flyway history |

## API

Responses are wrapped as `{"success": true, "data": …}`; errors as `{"status", "error", "message", "path", "details"}`.

| Method & path | Access | Description |
|---|---|---|
| `GET /api/products` (`?categoryId=`), `GET /api/products/{id}` | public | Products |
| `GET /api/categories`, `GET /api/categories/{id}` | public | Categories |
| `GET /api/carts` | public | Create a cart (no token) or fetch one (`X-Cart-Token` header) |
| `POST /api/carts/items`, `PATCH`/`DELETE /api/carts/items/{itemId}`, `DELETE /api/carts` | public | Cart changes; require `X-Cart-Token` |
| `POST /api/orders` | public | Place an order; sends a receipt to the customer and a notification to the admin |
| `POST /api/contact-messages` | public | Contact form; stored and emailed to the admin |
| `GET /api/orders`, `GET /api/orders/{id}` | **admin** (HTTP Basic) | Read orders |
| `GET /actuator/health[/liveness\|/readiness]` | public | Health and probes |

```bash
curl -s -u admin:dev-admin localhost:8081/api/orders
```

HTTP Basic sends credentials with every request: serve the API over **HTTPS** in production.

## Database migrations

Flyway migrations live in `src/main/resources/db/migration` and run automatically on startup; Hibernate only
*validates* the schema (`ddl-auto: validate`).

- Files must be named `V<number>__description.sql` (**two** underscores). Flyway silently ignores other names.
- **Never edit or rename a migration that has been applied** anywhere. Add a new `V<next>__…` file instead.
- Reset a local DB: `dropdb honey_dev && createdb honey_dev`, then start the app.

## Build and run with Docker

```bash
docker build -t honey-shop .
docker run --rm -p 8081:8081 --env-file .env honey-shop   # profile "prod" by default
```

Inside a container `localhost` is the container itself: use the real DB hostname (or `host.docker.internal`
for a Postgres on your Mac). Point your platform's probes at `/actuator/health/liveness` and
`/actuator/health/readiness`.

## Deployment checklist

- [ ] All required env vars set (see table); secrets come from your platform's secret store, not the repo
- [ ] `CORS_ALLOWED_ORIGINS` matches the exact frontend origin(s) (scheme + host, no trailing slash)
- [ ] Strong `ADMIN_PASSWORD`; API served over HTTPS
- [ ] Database backed up before the first deploy and before every release with new migrations
- [ ] SMTP credentials work and `MAIL_FROM_EMAIL` is allowed by the provider
- [ ] Health probes configured; `/actuator/health/readiness` returns `UP` after deploy
- [ ] Place a test order and send a test contact message; check both emails arrive

## Tests

```bash
mvn test
```

Covers the security rules (public vs admin endpoints, CORS preflight), API error responses, and email HTML escaping.

## Known gaps

- No rate limiting or CAPTCHA on order creation, the contact form, or the admin login.
- The `active` flag is not checked when ordering; duplicate product lines are not merged.
- The delivery fee is calculated for the email only and is not stored on the order.
