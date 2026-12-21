# NextRole web

React, TypeScript and Vite frontend. The application shell includes a dashboard
and workspace navigation. The dashboard reads the authenticated user's career
profile. The applications page supports listing and creating tracked applications;
the detail page supports editing, status history and transitions, archive and restore,
and interview management. Upcoming interviews are available from the dashboard.
Search, notifications and other product
workflows are not implemented. Public authentication screens are available at
`/login`, `/register`, `/verify-email`, `/forgot-password` and `/reset-password`.
Registration, verification, password recovery and login call the backend.
Verification and reset links use a
`token` query parameter and remove it from the current URL after success.

## Getting started

Use Node.js 24 and npm, then from `apps/web`:

```powershell
npm install
Copy-Item .env.example .env.local
npm run dev
```

Set `VITE_API_BASE_URL` to the absolute HTTP(S) URL of the API, including its
`/api/v1` prefix. Vite embeds `VITE_` variables in browser code: never put
secrets in them. Restart the dev server after changing environment files.
Configuration is validated when the app starts. Theme preference, but never
authentication tokens, is stored in browser local storage.

## Commands

`npm run typecheck`, `npm run lint`, `npm run test`, `npm run test:watch`,
`npm run build`, `npm run preview`, `npm run format`, and
`npm run format:check` are available. Tests use jsdom and do not need an API.

## Architecture

- `src/app` holds application providers and routes.
- `src/components/ui` contains the small set of shadcn components; use
  `src/components` for shared presentation and feature folders for product logic.
- `src/lib` validates public environment configuration and contains UI utilities.
- `src/services/api` provides the credentialed Axios client and normalized errors.
- `src/features/auth/api` defines the authentication contracts and API functions.
- `src/features/auth/context` holds the in-memory authentication state.
- `src/styles/globals.css` defines Tailwind v4 semantic light/dark tokens.

To add shadcn components, use `npx shadcn@latest add <component>` and review
the generated files. With the registry version used for this setup, the
generator imported `cn` from the external `cn` package instead of the configured
`@/lib/utils`; generated components were corrected to use the local helper and
the unnecessary package removed. Check imports when adding components.
If the local Node installation cannot verify the registry certificate but the
system trust store contains the required CA, set `NODE_USE_SYSTEM_CA=1`.

## API and CSRF

The client sends credentials and uses a 15-second default timeout (overridable
per request). Login, refresh and logout first call `GET /auth/csrf`, then send
the plain `XSRF-TOKEN` cookie as `X-XSRF-TOKEN`. The response `data` contains a
masked token and must not be used as the header. If the cookie is unavailable,
the request fails explicitly. On startup the provider initializes CSRF and attempts a single refresh. A valid
refresh cookie is rotated by the server, and the returned access token and
session ID are kept only in React memory. Invalid or revoked sessions become
unauthenticated; network, CSRF, server and malformed-response failures show a
recovery screen instead of assuming revocation. Retrying is explicit because a
timed-out rotation may already have completed on the server.

The workspace routes require authentication; login returns the user to the
requested workspace route. The account menu offers current-session and
all-device logout. If server logout fails, local state is cleared and a warning
explains that revocation was not confirmed. Logout-all refreshes once if the
server explicitly rejects an expired access token.

The API client attaches the bearer token only to non-authentication paths under
the configured API base URL. Concurrent 401 responses in the same application
instance share one refresh; eligible GET and HEAD requests are retried once.
Writes are never replayed automatically: after a 401 the user must retry them
explicitly. There is no cross-tab refresh coordination: simultaneous refreshes
in different tabs can trigger backend replay detection and revoke the session.
Use one tab until cross-tab coordination is implemented and security reviewed.
The refresh cookie is HttpOnly and never read by JavaScript.

The dashboard fetches `GET /career-profile` through the authenticated client.
A profile-not-found response shows onboarding; other failures offer a retry.
Completion is the rounded percentage of seven equally weighted sections:
name and email, headline and summary, at least one skill, experience, education
entry and project, and at least one career preference. This is a guidance
indicator, not a backend score. Queries are scoped to the current session and
removed when no longer observed. The protected profile page uses the existing
career profile API to create and edit profile details, experiences, skills,
education, projects and preferences. Salary amounts have no assumed time period.
Updates replace complete resources; concurrent edits on different devices can
overwrite one another because the API has no version conflict detection.

The application-tracking API integration is in `src/features/applications/api`;
the list and create UI uses its session-scoped keys with the
authenticated session ID, `enabled: isAuthenticated && !!sessionId` and
`gcTime: 0`, as with profile queries. After a successful write, call
`invalidateApplicationMutation` with the session captured when the write began;
never cache a mutation response under a different session. Do not retry writes
automatically. If a network or server failure leaves the outcome uncertain,
invalidate the same keys and show the latest server state before retrying.
The helper invalidates lists and the reserved application-dashboard key on
creation; list/detail on update; list/detail/upcoming/dashboard on archive or
restore; list/detail/history/dashboard on status changes; and interview lists
and upcoming queries on interview writes. Application updates also invalidate
upcoming interviews because company and job title are displayed there. The
dashboard key is reserved for future application metrics; no dashboard metrics
API or query currently exists. PUT operations replace editable fields and
require `expectedVersion`; salary amounts have no assumed time period.
Editing uses the version loaded when the form opened. A version conflict or
an uncertain write requires an explicit reload, which discards the draft.
Archived applications are excluded from the list; restore currently requires
opening a previously saved detail URL.
Interview dates are entered in the browser's local time zone and sent as UTC instants;
existing timestamps are preserved when the scheduled time is not edited. Interview
conflicts and uncertain writes require an explicit reload that discards the draft.

The following paths are relative to `/api/v1`. Successful JSON responses have
`{ success, message, data, timestamp }`; `data` is `null` for message-only
responses. Structured application errors have
`{ success: false, code, message, errors: [{ field, message }], timestamp }`;
security filters can also return an empty error response.

| Method and path                    | Request body             | Success                                                       |
| ---------------------------------- | ------------------------ | ------------------------------------------------------------- |
| POST `/auth/register`              | `{ email, password }`    | 202, `data: { message }` (generic)                            |
| POST `/auth/verify-email`          | `{ token }`              | 200, message-only                                             |
| POST `/auth/resend-verification`   | `{ email }`              | 202, message-only (generic)                                   |
| POST `/auth/login`                 | `{ email, password }`    | 200, session data and refresh cookie; CSRF required           |
| GET `/auth/csrf`                   | none                     | 200, masked string in `data` and CSRF cookie                  |
| POST `/auth/forgot-password`       | `{ email }`              | 202, message-only (generic)                                   |
| POST `/auth/reset-password`        | `{ token, newPassword }` | 200, message-only                                             |
| POST `/auth/refresh`               | none                     | 200, session data and rotated refresh cookie; CSRF required   |
| POST `/auth/logout`                | none                     | 204, clears refresh cookie; CSRF required                     |
| POST `/auth/logout-all`            | none                     | 204, clears refresh cookie; bearer access token required      |
| DELETE `/auth/sessions/{familyId}` | none                     | 204, bearer access token required; revokes one session family |

Session data contains `accessToken`, `tokenType`, `expiresIn` (seconds),
`expiresAt` (timestamp), and `sessionId` (UUID). There is no current-user
endpoint in this contract. The refresh cookie is `NEXTROLE_REFRESH`, HttpOnly,
`SameSite=Strict`, scoped to `/api/v1/auth`; `Secure` is enabled except in the
development profile. The readable CSRF cookie is `SameSite=Lax`, path `/`,
and follows that secure setting. No function reads or stores the refresh cookie.

The default localhost URL is an example. Different ports are different origins.
The backend's development-only CORS policy permits credentialed requests from
`http://localhost:5173`; other deployments need their own explicit policy or a
same-origin reverse proxy.
The browser must also be able to read the CSRF cookie: use a suitable shared
hostname, cookie scope and HTTPS/SameSite settings for the deployment. A
frontend on a different hostname cannot read a host-only backend cookie. These
requirements must be resolved when integrating the authentication flow.

## Manual integration verification

Use an isolated database and dedicated test account; do not use or delete
ordinary developer data. Configure the backend `dev` profile, its database,
and JWT settings as described in
`docs/architecture/transactional-email.md`. Start the API at
`http://localhost:8080` and Vite at `http://localhost:5173`. The dev profile
does not send verification email; obtain the development-only token from the
API console as documented there. Protect the console output as a secret.
Password reset email is
unavailable unless the `resend` profile is explicitly enabled.

Register and open the locally constructed verification link for the dedicated account,
then sign in. Reload and verify the dashboard is restored. In browser developer
tools, check that a protected Career Profile request uses a bearer header and
that a controlled expired-token request obtains a rotated session; never copy
tokens or cookie values into logs or reports. Exercise simultaneous protected
GET requests, sign out, verify protected routes redirect to login, then sign in
again, sign out all devices and confirm the old session cannot be restored.
Use a controlled test setup to simulate expiry; do not alter production tokens.

This is not a production-readiness claim: deployment requires a security review,
HTTPS, appropriately scoped cookies and CORS, verified email delivery, secret
management, and cross-tab rotation handling.
