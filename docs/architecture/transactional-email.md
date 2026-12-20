# Transactional email

The `prod` or explicitly enabled `resend` profile uses the existing Resend
sender for verification and password-reset emails. Configure:

- `RESEND_API_KEY`: Resend API key.
- `RESEND_FROM_EMAIL`: sender email address, using a domain verified with Resend.
- `FRONTEND_BASE_URL`: absolute HTTPS frontend base URL, without credentials,
  query or fragment. When `dev` is active and `prod` is not, HTTP is also
  allowed for `localhost` only, e.g. `http://localhost:5173`. The application appends `/verify-email?token=...` and
  `/reset-password?token=...`; the paths must be routed to the frontend.

The `prod` and `resend` profiles fail startup when the settings are missing or
invalid. `prod` requires HTTPS even if `dev` is also active. There is no
logging-sender fallback in production. In automated tests, the `test` profile
excludes Resend even when combined with other profiles, and tests explicitly
import a test-only sender. That sender is not packaged with the application;
do not use the `test` profile in deployments.

## Development verification

The `dev` profile without `prod`, `resend`, or `test` does not send verification
email and does not require an email provider or verification secret. From
`apps\api\career-api`, with the existing database and JWT settings configured, run:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

Register a dedicated local test account through the frontend or
`POST /api/v1/auth/register`. Find the warning labeled `Development-only
verification token` for that account in the API console. Open the frontend
`/verify-email?token=<token>` page locally and submit it. To resend, use the
frontend action or `POST /api/v1/auth/resend-verification` and use the latest
logged token; the previous token is invalid.

The token is a credential: restrict access to console output and log files,
avoid copying it into shared systems, and never enable this development profile
in shared or production deployments. The logging sender is disabled when
`prod`, `resend`, or `test` is active, including alongside `dev`. Database
tokens remain hashed, expire, and are single-use; public responses do not
include them.

Password-reset delivery is **unavailable** in this development profile.
The API retains its generic recovery response; the sanitized after-commit log
reports `PasswordResetDeliveryUnavailableException`. No reset email is sent.
For local email testing, explicitly enable `dev,resend` and provide the Resend
settings above. Development token logging is disabled in that mode.
Only use localhost HTTP for development; emailed localhost links work only on
the machine running that frontend.

The sender posts to Resend over HTTPS using 5-second connection and 10-second
request timeouts, rejects non-2xx responses or a missing provider message ID,
and does not automatically retry. Resend acceptance is not proof of inbox
delivery; monitor provider delivery events separately.

Email dispatch happens after the database transaction commits. The existing
executor records a sanitized delivery failure but does not roll back the
committed token or change the generic API response, avoiding account enumeration.
Diagnostics contain only the failure category, HTTP status when available, and
exception class. Unknown, malformed, or oversized provider errors are reported
as `UNKNOWN_FAILURE`; provider response bodies and messages are never logged.
There is no durable outbox, automatic retry or guaranteed delivery: an outage or
process failure can leave an unused token without a delivered email. Users can
request a new link; operators should monitor the sanitized failure logs. Repeated
requests invalidate earlier links as dictated by the existing identity flow.

Treat links as secrets: use HTTPS, avoid logging full URLs at proxies and in
analytics, and configure the frontend with a restrictive referrer policy.
The frontend URL and email links must point to a trusted deployment.
