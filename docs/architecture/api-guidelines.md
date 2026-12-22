# API guidelines

## Scope and trust boundaries

The Java core exposes the product API to the React client and an authenticated internal contract to the Python AI service. The core publishes an OpenAPI/Swagger contract; API paths below illustrate resource semantics, not an already implemented or exhaustive interface. Version public and internal contracts deliberately and define compatibility and deprecation policies before release.

Use HTTPS, validate input, and authenticate and authorize every private operation. Derive the user identity from trusted authentication context, never a client-supplied owner ID. Validate ownership and cross-resource consistency on every read and write, including execution polling, proposal review, file access and approval. Shared jobs expose only source-permitted data. Use least-privilege service credentials and encrypted service-to-service traffic; the credential protocol is an open deployment decision. Do not expose AI provider credentials to clients.

## Request and response conventions

- Use JSON for structured resources, UTF-8, consistent resource identifiers and explicit pagination for lists. Define upload formats and limits before launch. The core validates and scans uploaded files and controls private object keys; any direct storage access must be short-lived and scoped to the authorized user and object.
- Document status codes and a consistent error envelope with a stable code, safe message and correlation ID. Use `400` for invalid input, `401` for missing or invalid authentication, `403` for forbidden actions, `404` for absent or intentionally concealed resources, `409` for state or revision conflicts, and `5xx` for unexpected service failures. Do not reveal secrets or another user's data.
- Return stable references rather than internal storage paths or provider details. Source attribution and permitted source references accompany job results. Missing profile facts and unknown match inputs must not be presented as confirmed negatives.
- Support idempotency keys for AI workflow creation and resume approval. Scope keys to the authenticated user and operation, bind them to request content, and reject reuse with different content. Retain the original result for the documented key lifetime. Atomic database constraints and state transitions prevent duplicate finalization even across retries or differing keys.
- Use revisions or equivalent conditional writes for profile updates and resume approvals; reject stale updates instead of silently overwriting. A stale resume proposal cannot be approved: return `409` with a safe reason and require regeneration as described in the architecture.

## Job application API

Authenticated users can create and list private applications at `POST` and `GET /api/v1/applications`, retrieve or replace one at `GET` and `PUT /api/v1/applications/{id}`, and archive or restore it at `POST /api/v1/applications/{id}/archive` or `/restore`. Repeated archive and restore calls are idempotent. Detail and update also work for archived records; lists exclude them. Foreign-owned and nonexistent IDs return the same 404.

Create defaults the status to `SAVED` and currency to `INR`. The replacement PUT accepts the editable fields and requires `expectedVersion`, taken from the previous response's `version`; omitted optional fields are cleared, except omitted or null currency defaults to `INR`. Status is not editable through PUT. A stale version returns `409 VERSION_CONFLICT`; reload before retrying. Salary amounts have no implied period.

The list accepts zero-based `page` (default 0), `size` (default 20, maximum 100), `status`, and case-insensitive substring filters `company` and `title`. `sort` is one `field,direction` pair; fields are `updatedAt`, `createdAt`, `companyName`, `jobTitle`, `applicationStatus`, and `id`, with `asc` or `desc` directions. The default is `updatedAt,desc`, with ID in the same direction as a deterministic tie-breaker. Invalid or repeated parameters return 400. The response's `data` contains `items`, `page`, `size`, `totalElements`, and `totalPages`.

`POST /api/v1/applications/{id}/status` accepts `status`, `expectedVersion`, and an optional `note` of at most 2,000 characters, and returns the updated application. Any different valid status is allowed; the current status yields `400 SAME_APPLICATION_STATUS`, and a stale version yields `409 VERSION_CONFLICT`. Changing status does not modify `appliedDate`. `GET /api/v1/applications/{id}/status-history` returns an array of `previousStatus`, `newStatus`, `changedAt`, and `note`, ordered by timestamp and then history ID. Both endpoints require ownership and work for archived applications.

Interview rounds use `POST` and `GET /api/v1/applications/{id}/interviews` and `PUT` and `DELETE /api/v1/applications/{id}/interviews/{interviewId}`. PUT replaces editable fields and requires `expectedVersion`; stale writes return `409 VERSION_CONFLICT`. A scheduled round requires `scheduledAt`; the other statuses allow it to be null. The list is ordered by schedule ascending, then ID, with unscheduled rounds last. DELETE returns 204. Archived applications' rounds remain accessible through their owned parent.

`GET /api/v1/applications/upcoming-interviews` returns only scheduled interviews at or after the server's current time, excluding archived applications. Its `data` contains `items`, `page`, `size`, `totalElements`, and `totalPages`; each item has an `interview`, `companyName`, and `jobTitle`. It accepts zero-based `page` and `size` (default 20, maximum 100), ordered by schedule and ID ascending. Interview changes do not change application status or its history.

## Resume foundation API

`POST /api/v1/resumes` creates an owned metadata record with a required nonblank
`title` of at most 150 characters. It creates no versions. `GET /api/v1/resumes`
lists owned records using zero-based `page` and `size` (default 20,
maximum 100), ordered by updated time and ID descending. The optional
`archived` parameter is `true` for archived records or `false` for active
records; omitting it defaults to `false`. Invalid or repeated values return
`400 INVALID_QUERY_PARAMETER`. `GET
/api/v1/resumes/{id}` returns `data.resume` and chronological-by-version-number
`data.versions`; it also works for archived records. Version metadata omits the
private storage key. Foreign and nonexistent resources return 404.

`PUT /api/v1/resumes/{id}` accepts `title` and `expectedVersion` and returns
409 `VERSION_CONFLICT` for a stale version. `POST .../{id}/archive` and
`POST .../{id}/restore` are idempotent and do not delete versions. `POST
.../{id}/active-version` accepts `versionId` and `expectedVersion`; the version
must belong to the same resume and be `READY`, and the resume must not be
archived. An archived resume yields `400 RESUME_ARCHIVED`, a non-ready version
yields `400 RESUME_VERSION_NOT_READY`, and a stale version yields 409.
No upload, version-creation, file download, processing or permanent-deletion
endpoint is implemented.

## Long-running AI operations

An accepted request returns `202 Accepted` with an execution identifier, current state and a status resource, for example `GET /agent-executions/{id}`. Polling is the initial status delivery mechanism. Responses expose safe failure information for `FAILED` and a private reviewable proposal when `WAITING_FOR_APPROVAL`; they never report completion before the business result is durable. The [state machine](system-architecture.md#asynchronous-execution-and-approval) is authoritative. A failed operation is not returned as a successful generated result.

The AI service receives only the minimum context and execution/attempt identifiers needed for the workflow. Inputs and outputs are versioned, structured and schema-validated using Pydantic in Python and independently validated in Java. The core verifies owner, allowed references, evidence, input revisions and business rules before committing any result. Provider content is untrusted and cannot authorize actions or directly change business records. Timeouts, invalid structured output and exhausted retries yield visible failure.

## Resume review and approval

1. The user requests a proposal for a master resume and job; the core checks access and creates a durable execution.
2. The core presents the generated proposal, changes and evidence to the same authorized user in `WAITING_FOR_APPROVAL`. Unsupported or ambiguous claims are excluded or flagged for correction, not represented as established facts; unresolved flagged claims cannot be finalized. Proposal availability is not approval.
3. An explicit approval operation, such as `POST /agent-executions/{id}/approval`, includes the reviewed proposal revision and is idempotent. The core rechecks ownership, state and input revisions. In one guarded finalization process it saves a separate job-specific version and moves the execution to `COMPLETED`. The original upload and master remain unchanged.
4. An explicit rejection operation records a safe reason and moves the execution to `FAILED` without saving a finalized version. Abandonment does not approve it. A stale proposal requires regeneration; a conflict response never saves the stale version.

Finalization across database and object storage must tolerate retries and crashes without exposing a partial version or creating duplicates. A `COMPLETED` response is returned only once finalized metadata and the associated private object are durable. Cleanup of unreferenced staged objects follows the retention policy.

## Privacy and observability

Collect and transfer only data required for the requested purpose; honor recorded choices and applicable legal obligations. Do not place resume contents, personal data, prompts, access tokens or secrets in URLs, default logs, traces or error bodies. Propagate correlation and execution IDs across services without embedding personal data. Apply rate limits and abuse protection, and monitor failures and latency without disclosing sensitive content. See the [product privacy requirements](../prd/product-requirements.md#non-functional-requirements-and-release-gates).
