# Inkfold API

Spring Boot 4.1 backend for the Inkfold Angular app. Java 25 (LTS), Maven, H2 file database, Flyway migrations.

## Run

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\temurin-25.0.5"
.\mvnw.cmd spring-boot:run      # API on http://localhost:8080
.\mvnw.cmd test                 # security and API tests
```

Data is stored in `./data/inkday.mv.db` (git-ignored). Delete that file to start over.

## Endpoints

All `/api` routes except sign-up, sign-in and `/api/auth/csrf` need a signed-in session. Dates are `YYYY-MM-DD`, times `HH:mm`.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/auth/csrf` | Sets the `XSRF-TOKEN` cookie before the first sign-in |
| POST | `/api/auth/register` | Create an account (signs in, adds example entries) |
| POST | `/api/auth/login` | Sign in |
| POST | `/api/auth/logout` | Sign out |
| GET | `/api/auth/me` | Current user |
| DELETE | `/api/account/data` | Delete every entry and contact (clears the examples) |
| POST | `/api/auth/password-reset` | **Public.** Email a reset link `{email}` (always 202) |
| POST | `/api/auth/password-reset/confirm` | **Public.** Set a new password `{token, newPassword}`; signs out everywhere |
| POST | `/api/auth/verify-email` | **Public.** Confirm the email address `{token}` |
| POST | `/api/account/verify-email/resend` | Send the confirmation email again (at most once a minute) |
| GET | `/api/account/export` | ZIP of everything: `inkfold-export.json` plus each document file |
| POST | `/api/account/delete` | Delete the account and everything in it `{password}` |
| GET | `/api/diary?from=&to=` | Entries, alerts and repeating reminders for up to 62 days |
| GET | `/api/diary/{date}` | One diary page |
| GET | `/api/reminders/due?date=` | Reminders and alerts that go off that day |
| POST | `/api/diary/{date}/todos` | Add a to-do |
| GET, PATCH, DELETE | `/api/todos/{id}` | Read, change text/done, delete |
| PUT, DELETE | `/api/todos/{id}/reminder` | Set or remove a reminder `{time, repeat: none\|daily\|weekdays}` |
| PUT, DELETE | `/api/todos/{id}/alert` | Set or remove a calendar alert `{date, time, before: 0\|10m\|1h\|1d\|1w}` |
| POST | `/api/diary/{date}/activities` | Log an activity |
| PUT, DELETE | `/api/activities/{id}` | Change or delete an activity |
| POST | `/api/diary/{date}/memories` | Add a memory |
| PATCH, DELETE | `/api/memories/{id}` | Change text, mood or pin; delete |
| GET | `/api/contacts?linkedDate=&q=` | List, filter by linked date, or search |
| POST | `/api/contacts` | Create a contact |
| GET, PUT, DELETE | `/api/contacts/{id}` | Read, replace, delete |
| GET | `/api/documents?linkedDate=&q=` | List scanned documents, filter by linked date, or search |
| POST | `/api/documents` | Upload a scan (multipart: `file`, optional `thumbnail` JPEG, `metadata` JSON `{title, format: pdf\|jpeg\|png, pageCount, linkedDate?, notes?}`) |
| GET, PUT, DELETE | `/api/documents/{id}` | Read, replace details (`linkedDate: null` unlinks), delete with its file |
| GET | `/api/documents/{id}/file?download=` | The PDF or image |
| GET | `/api/documents/{id}/thumbnail` | The JPEG preview |
| GET, POST | `/api/documents/{id}/shares` | List active share links; create one `{expiresIn: 1h\|1d\|7d}` (the URL is returned once) |
| DELETE | `/api/documents/{id}/shares/{shareId}` | Revoke a share link |
| GET | `/api/shared/{token}` | **Public.** Download through a share link |

Errors are RFC 9457 problem details; validation errors include an `errors` map of field → message.

## Security

- **Sessions, not tokens in JavaScript.** Sign-in creates a server-side session held in an `HttpOnly`, `SameSite=Lax` cookie. The session id is rotated on sign-in (no fixation) and the password hash is erased from the session.
- **CSRF.** Every state-changing request must echo the `XSRF-TOKEN` cookie in the `X-XSRF-TOKEN` header; the token is rotated on sign-in.
- **CORS.** Only origins in `inkday.cors.allowed-origins` (default `http://localhost:4200`) may call `/api/**` with credentials. Wildcards are refused at startup.
- **Per-user data.** Every query is scoped to the signed-in user's id. Someone else's record answers 404, never 403, so ids can't be probed.
- **Passwords.** BCrypt via Spring's delegating encoder; 12–72 characters; must differ from the email.
- **Abuse limits.** Sign-in, sign-up, password-reset, email-confirmation and account-deletion requests are limited to 10 per IP per 5 minutes (429 with `Retry-After`). Request bodies over 64 KB are refused (413).
- **Validation.** Bean Validation on every request body: lengths, time and phone formats, email, enum values, date ranges.
- **Headers.** CSP `default-src 'none'; frame-ancestors 'none'`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cross-Origin-Resource-Policy`, HSTS on HTTPS, `no-store` caching.
- **Documents.** Uploads are capped at 20 MB (all other requests at 64 KB). Each file's leading bytes must match its declared type (PDF, JPEG or PNG), so an HTML or script file can't be stored as a "PDF". Files live outside any web root in `./data/documents/<user>/<document>`, named by UUID only; download names are sanitised; responses are `no-store` with `nosniff`.
- **Share links.** Tokens are 256-bit random values; only their SHA-256 hash is stored. Links expire (1 hour, 1 day or 7 days), can be revoked at any time, are limited to 20 active per document, are always served as downloads with `X-Robots-Tag: noindex`, and expired ones are purged hourly. Unknown, expired and revoked links all answer 404.
- **Least exposure.** Only `/actuator/health` is public, without details. The H2 console isn't included. Error responses never include stack traces or messages from exceptions. Everything not listed is denied.

## Before deploying

Production runs with `SPRING_PROFILES_ACTIVE=prod` (see `application-prod.properties` and [docs/deploy-azure.md](../docs/deploy-azure.md)):
- **Database:** PostgreSQL.
- **Web sign-ins:** stored in the database (Spring Session JDBC), so restarts and deploys don't sign people out.
- **Scanned files:** Azure Blob Storage, signed in with the managed identity.
- **Email:** Azure Communication Services.
- **Behind App Service:** the client address is read from `X-Forwarded-For`, and cookies are Secure.

| Setting | Environment variable |
|---|---|
| Database URL, user, password | `INKDAY_DB_URL`, `INKDAY_DB_USER`, `INKDAY_DB_PASSWORD` |
| The website's and apps' origins, comma-separated | `INKDAY_CORS_ORIGINS` |
| Shared domain for the XSRF cookie (website on `app.`, API on `api.`) | `INKDAY_COOKIE_DOMAIN` |
| Blob Storage endpoint and container | `INKDAY_BLOB_ENDPOINT`, `INKDAY_BLOB_CONTAINER` |
| Public API address (share links) and website address (email links) | `INKDAY_PUBLIC_API_URL`, `INKDAY_WEB_URL` |
| Email endpoint and sender | `INKDAY_MAIL_ENDPOINT`, `INKDAY_MAIL_FROM` |
| Monitoring (switches on the agent in the Docker image) | `APPLICATIONINSIGHTS_CONNECTION_STRING` |

During development, files go to `./data/documents` (`INKDAY_STORAGE_TYPE=local`) and emails to the log (`INKDAY_MAIL_TYPE=log`). The sign-in rate limiter is in memory, per instance.

**Container:** `docker build -t inkfold-api backend/`. It builds with Java 25 and runs on a JRE as a non-root user.
