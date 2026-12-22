# Resume storage reliability design

**Status:** Decisions and detailed proposals for future work; V8 provides operation and attempt tables, but no durable staging coordinator, S3 adapter or recovery worker is implemented.

**Approved policy update:** [ADR-009](adr/009-storage-operation-reliability.md) records the approved retention, lease, staging-capacity, and orphan-recovery policies. It supersedes conflicting open questions or recommendations in this proposal; other implementation details remain proposals.

**Configuration update:** Current storage configuration is consolidated under `app.resume.storage`; see [the storage foundation](resume-storage-foundation.md) for implemented settings and limitations. The historical configuration inventory below reflects the state when this design was written.

**Tombstone design:** [Storage operation and destination-key tombstone design](storage-tombstone-design.md) proposes permanent registries and a V8 migration strategy, and records the decisions adopted in ADR-009. It does not establish an implemented guarantee.

**Decision update:** [ADR-009](adr/009-storage-operation-reliability.md) now settles per-environment authority, instance-local staging, lost-response recovery and lock-protected publication. The [C2A-R3 review](storage-tombstone-design.md#c2a-r3--architecture-decision-review) records the decisions and remaining implementation approvals; none is implemented or validated by this document.

## 1. Executive summary

Use each environment's PostgreSQL authority to permanently reserve an operation ID unique within that environment and to select at most one exact S3 object version as the published result. Cross-environment uniqueness is not guaranteed. Keep a separate durable record for each physical S3 attempt, with a different server-generated key per attempt. Stream into private, bounded disk staging, calculate SHA-256 over observed bytes, and upload only after validation with an accurate length and replayable body.

There is no atomic transaction spanning PostgreSQL and S3. A lease or database fencing token cannot cancel an S3 request already in flight. A timed-out request can complete after its worker loses the lease. Therefore the design guarantees **at most one logically published result per operation**, not one physical S3 object. An unselected or late object remains private, is never served or parsed, and requires version-specific orphan reconciliation and cleanup. Database unavailability means no new writes, copies, publication, or authorization decisions.

**Assumptions to verify, not observed facts:** the bucket `nextrole-resume-storage` in `ap-south-1` is private, versioning is enabled, SSE-S3 is enabled, Block Public Access is enabled, and its policy requires HTTPS. The policy `NextRoleResumeStorageAccess` is reported to exist, but its document, attachment, and effective permissions were not available in the repository. No AWS inspection was performed.

## 2. Current architecture and limitations

Paths below are relative to the repository root.

- `apps/api/career-api/src/main/java/com/developercareeros/api/resume/storage/ResumeObjectStorage.java` declares `writeQuarantine(UUID, DocumentFormat, InputStream, String)`, `findQuarantine(UUID)`, `findVerified(UUID)`, `read(StoredObjectId)`, `metadata(StoredObjectId)`, `promote(StoredObjectId, UUID)`, and `deleteTemporary(StoredObjectId)`. This design does not change those signatures. The writer owns and closes input; the caller closes returned read streams.
- `StoredObjectId.java` holds bucket, key, and version ID; `StoredObjectMetadata.java` holds identity, length, SHA-256, and format. The ID rejects blank fields but currently accepts the literal S3 version ID `null`. Both records redact their `toString()` output.
- `StorageException.java` defines `OBJECT_NOT_FOUND`, `OBJECT_ALREADY_EXISTS`, `OBJECT_TOO_LARGE`, `STORAGE_UNAVAILABLE`, `CHECKSUM_MISMATCH`, `INVALID_OBJECT_IDENTITY`, `INCOMPLETE_TRANSFER`, and `UNSUPPORTED_FORMAT`; these are codes on one runtime exception, not separate subclasses.
- `InMemoryResumeObjectStorage.java` serializes operations within one process, stages at most the configured limit plus one byte in heap, computes lowercase hexadecimal SHA-256, and publishes only after input closes successfully. UUIDv4 operation IDs determine keys and mock version IDs. A successful ID remains reserved after deletion only until process restart. It has a 32 MiB logical object cap and 4,096 identity cap; it is not distributed or durable.
- `StorageProperties.java` and `StorageConfiguration.java` use `app.resume.storage`; disabled is the current default. Memory is limited to dev/test, and selecting enabled S3 fails as unimplemented. Separately, `S3StorageProperties.java` and `S3StorageConfiguration.java` use `nextrole.storage.s3.enabled` to create only an S3 client. `application.yaml` sets this flag to false, region to `ap-south-1`, and the reported bucket. Enabling that client does not select a storage adapter.
- `apps/api/career-api/pom.xml` imports AWS SDK v2 BOM 2.61.4 and S3. The client sets the region and uses the SDK default credential chain. No explicit timeouts/retry policy is configured. Spring owns the `S3Client` bean; verify close behavior in tests.
- `apps/api/career-api/src/main/resources/db/migration/V7__create_resume_schema.sql` and `resume/domain/ResumeVersion.java` store a key and checksum, but not a bucket or S3 version ID. Resume version metadata and status are mapped `updatable = false`; a processing workflow needs separate future design.
- `careerprofile/security/JwtCurrentUserProvider.java` derives the current user from the authenticated JWT. `resume/repository/ResumeRepository.java` and `resume/service/ResumeVersionAllocator.java` show owner-scoped lookups and parent-row locking.
- Existing storage tests under `src/test/java/com/developercareeros/api/resume/storage/` cover the memory adapter and configuration binding/client creation, not S3 operation behavior. `docs/architecture/resume-storage-foundation.md` predates the SDK/client and is partially stale.

No ownership, authorization, malware scanning, persistence, or lifecycle state is present in `ResumeObjectStorage` itself. Its `find*` methods accept only an operation ID and are **internal**, not authorization boundaries. A future authenticated application service must bind an operation to a JWT-derived owner and authorize every call; never infer authority from a UUID or expose storage identities to clients. Workers use a distinct privileged internal path and persisted ownership, not a forged JWT context.

## 3. Proposed component architecture

```mermaid
flowchart LR
    U[Authenticated caller] --> A[Owner-scoped orchestration]
    A --> R[(PostgreSQL operation and attempt ledger)]
    A --> S[Private bounded staging]
    A --> I[Existing ResumeObjectStorage boundary]
    I --> D[S3 adapter]
    D --> R
    D --> S3[(Private versioned S3)]
    W[Reconciliation and cleanup worker] --> R
    W --> S3
    W --> S
    A --> M[Future fail-closed scanner workflow]
```

**Recommendation:** a dedicated orchestration service creates an owner-scoped reservation *before* calling the existing storage methods. The S3 adapter resolves that reservation by operation ID in its environment and requires the appropriate type/state; it must not create ownerless operations. The read/metadata/delete entry points also require an upstream authorized workflow or trusted worker. Background recovery uses the persisted owner and an explicitly authorized worker identity. Define and test transaction boundaries so self-invocation cannot bypass them.

The orchestration/adapter split must avoid an uncommitted reservation being invisible to a separate transaction: commit reservation and attempt records before external I/O. Perform database claims and completion in short transactions, never hold a row lock while streaming or waiting on S3. The adapter returns only the DB-selected committed exact identity. A failure to commit means an uncertain outcome, not success.

## 4. Database reservation model

**Recommendation:** use `storage_operations` for the logical operation and `storage_operation_attempts` for physical attempts. A single table cannot safely represent late requests and multiple keys/versions without losing recovery evidence.

- `operation_id` is permanently unique within the environment across both upload and promotion, not across environments. `owner_id` is derived from JWT by the owner-scoped orchestrator and is never accepted from a public request body. Store an immutable request fingerprint over type and canonical intent fields: owner, resume/workflow reference if applicable, format, expected checksum, and, for promotion, exact source identity. Compare individual authoritative fields as well; do not make a client-supplied digest the sole authorization or identity proof.
- Insert the reservation with a unique constraint inside a short transaction. On conflict, query **by ID and owner**; a foreign owner receives the same not-found response as an absent resource, with no existence disclosure. Matching owner but different type or immutable parameters is a conflict, not a retry. The current write contract reports an already completed duplicate as `OBJECT_ALREADY_EXISTS`; `findQuarantine`/`findVerified` allow an authorized caller to retrieve the committed result. Close duplicate request streams.
- A same-owner concurrent duplicate observes the active claim and must not start another attempt. The orchestration layer may return a pending/conflict response; map internal temporary unavailability to an existing code without inventing a public contract. Retrying after a safe pre-S3 failure uses the **same operation ID** and matching intent; it may require the caller to resend bytes.
- Claim with a short `SELECT ... FOR UPDATE`, increment a monotonically increasing fencing generation, persist a random lease token and expiry based on database time, and commit. Create an attempt row with a new UUID and a unique generated key before issuing a request. Extend a live lease conditionally. Publication checks the state, token, generation, eligible attempt and fresh database time after acquiring the row lock and again in the final conditional mutation. That live mutation authorizes publication only if the transaction commits; the lock is held continuously through commit, which may occur after lease expiry. A worker acquiring the lock after expiry cannot authorize publication. Expiry does not stop its remote request. See the [decision review](storage-tombstone-design.md#3--lease-expiry-and-publication-linearization).
- `expires_at` is an intake/retry deadline, not a reservation deletion time. After expiry, reject new attempts; reconcile known/in-flight attempts and clean up before terminal `EXPIRED`. If an attempt was selected before expiry, complete the recorded recovery decision under the lock. Preserve operation IDs after failure, expiry, or object deletion using retained rows or a durable tombstone; do not reuse them.
- An upload starts with format and optional expected checksum; its observed length and digest become immutable when staging succeeds. A promotion binds the exact authorized, scan-approved source bucket/key/version and associated digest/length. Reject source substitution or a different promotion intent on duplicate IDs.
- `COMPLETED` means a result was selected and committed, **not** scanned, parsed, active, or downloadable. Access requires a separate fail-closed workflow and owner authorization. Retain the completed record after temporary deletion; track physical availability/deletion separately so audit history does not pretend the object still exists.

## 5. State-transition diagram

```mermaid
stateDiagram-v2
    [*] --> RESERVED: atomic owner-scoped insert
    RESERVED --> IN_PROGRESS: claim and create attempt
    IN_PROGRESS --> COMPLETED: fenced commit of exact result
    IN_PROGRESS --> FAILED_RETRYABLE: known no remote effect
    IN_PROGRESS --> RECONCILIATION_REQUIRED: unknown remote outcome / expired lease
    IN_PROGRESS --> FAILED_FINAL: invalid input before remote effect
    FAILED_RETRYABLE --> IN_PROGRESS: matching intent, new claim
    RECONCILIATION_REQUIRED --> COMPLETED: verified candidate and fenced selection
    RECONCILIATION_REQUIRED --> FAILED_RETRYABLE: isolated old attempt and retry allowed
    RECONCILIATION_REQUIRED --> FAILED_FINAL: unrecoverable and no publication
    RESERVED --> EXPIRED: intake expires with no in-flight attempt
    FAILED_RETRYABLE --> EXPIRED: deadline expires
    RECONCILIATION_REQUIRED --> EXPIRED: no selected result; recovery decision recorded
```

`COMPLETED`, `FAILED_FINAL`, and `EXPIRED` are terminal for logical publication; a late S3 response never reopens them. Physical orphan cleanup continues independently after terminal state. `FAILED_RETRYABLE` means an attempted remote effect is known absent **or** the prior uncertain attempt was isolated under its own never-reused key and placed under ongoing orphan watch. It does not assert that a timed-out S3 request was cancelled. A failed operation ID remains reserved even when it cannot be retried.

## 6. Upload sequence

```mermaid
sequenceDiagram
    participant C as Authorized caller
    participant O as Owner-scoped orchestrator
    participant DB as PostgreSQL
    participant T as Private staging
    participant S as S3 adapter and bucket
    C->>O: operation ID, format, stream, optional checksum
    O->>DB: reserve owner and immutable intent; commit
    O->>DB: claim lease, create unique attempt key; commit
    O->>DB: reserve instance-local staging capacity; commit
    O->>T: stream, count limit+1, SHA-256, close input
    T-->>O: known size and digest or failure
    O->>DB: persist trusted staged facts and sending attempt; commit
    O->>S: PutObject, unique attempt key, known length
    S-->>O: actual version ID or uncertain outcome
    O->>DB: fenced select exact version and commit
    O-->>C: stored metadata only after commit
    O->>T: delete staged file; monitor failures
```

1. Generate operation and attempt IDs server-side using secure random UUIDs; keys contain only server-controlled prefixes and opaque IDs, never filenames, emails, or client paths. A client retry may present the existing operation ID, not choose a new destination.
2. Before network I/O persist the attempt's unique destination bucket/key, expected trusted metadata, source if any, and send state. Stage bytes; reject empty, over-limit, unsupported format, bad checksum, or failed input close. A format label is not structural validation or malware clearance.
3. Use a single `PutObject` with known length and a replayable staged body. Send the actual content checksum in the SDK-supported representation if using S3 checksum verification; hex in the domain and S3's encoded checksum representation must be converted explicitly. The exact headers and SDK retry behavior must be verified against SDK 2.61.4 and AWS in a later authorized contract test.
4. Require the actual nonblank, non-literal-`null` returned version ID. A successful response without one may have created an object; do not treat it as a clean failure. Stop publication, record an uncertain configuration incident and reconcile.
5. Commit the selected exact bucket/key/version, length, digest, and format using the fenced conditional update. Only after commit return success. If the response or database acknowledgement is lost, the caller reconciles; do not blindly repeat the same remote write. Delete the staging file after the attempt no longer needs it, and track cleanup failure.

## 7. Promotion sequence

```mermaid
sequenceDiagram
    participant O as Authorized scanner workflow
    participant DB as PostgreSQL
    participant S as S3 adapter and bucket
    O->>DB: reserve promotion with exact scan-approved source; commit
    O->>DB: claim and persist distinct destination attempt key; commit
    O->>S: CopyObject exact source bucket/key/version to attempt key
    S-->>O: destination version ID or uncertain result
    O->>DB: fenced selection of destination exact version; commit
    O-->>O: expose only selected committed result to later workflow
```

Before copy, authorize the owner, confirm a persisted successful scan applies to the **exact source version and checksum**, and ensure the source is still eligible. Encode the source key and version correctly for the SDK. Preserve or deliberately replace trusted metadata; capture and validate the actual destination version. Concurrent requests for the same operation are serialized by the reservation claim. If a stale copy later completes under a different attempt key, it is an orphan, never a second published result. Different operation IDs remain distinct logical operations; any product rule limiting multiple promotions of the same source requires an additional unique business constraint.

No ordinary caller receives S3 access to quarantine or unselected verified objects. A future download or parser must check the committed reservation and the relevant clean-scan/workflow authorization, then read the exact selected version. Promotion alone never sets a resume version to `READY` or active.

## 8. Reconciliation, conditional writes, and deletion

Use a persistent worker claim with lease/generation, bounded retries, backoff and jitter, and a queue/index on due operations. Every attempt retains its unique key, expected internally calculated checksum, size, format, source version, operation ID and attempt ID. After an ambiguous outcome:

1. If DB already contains a committed result, return that recorded exact identity; do not substitute the current/latest S3 version. A missing recorded version is an integrity incident, not permission to select another version.
2. Inspect the specific attempt key. If a candidate exists, obtain its actual S3 version ID and perform an **exact-version** metadata/read verification before a fenced commit. Metadata includes server-written operation/attempt IDs and expected digest/size, but is only supporting evidence: client-provided metadata must never be copied as authoritative. Verify checksum using an S3-validated checksum where available or read and hash the exact version; check size and format against DB. These checks rely on exclusive, least-privilege application writers and immutable, never-reused attempt keys.
3. If multiple versions or unexpected metadata appear at one attempt key, do not choose latest or guess. Use version listing and exact-version inspection only if the worker has permission; quarantine the incident for explicit safe resolution. If uniqueness of the observed candidate cannot be established, leave it unresolved. If `HeadObject` is absent, that observation does **not** prove a timed-out request will never arrive.
4. If retry is authorized, fence the old worker, mark the old key as watched, and allocate a **new attempt key**. An eventual old write cannot win the database selection. Keep the old attempt ledger and repeatedly sweep late/orphan versions according to a reviewed retention and monitoring policy. A timeout or waiting interval alone is not mathematical proof that a remote request has stopped. If the system cannot safely monitor/clean the key, stop and require manual intervention.
5. Mark `COMPLETED` only in a transaction that proves the reservation is still eligible and the candidate is the selected attempt; unique constraints prevent multiple logical winners. If a competing winner already exists, preserve it and schedule the other candidate for cleanup.

S3 conditional `PutObject` can reduce same-key races where supported, but a preflight `HeadObject` followed by PUT or COPY is **not atomic**. An S3 delete marker or object deletion also means a key-level condition is not a permanent operation-ID tombstone. Copy source preconditions do not by themselves guarantee create-only destination publication. Do not rely on SDK automatic retry for a non-idempotent physical write/copy without proving its behavior; use explicit bounded attempts and unique keys. Ensure no lifecycle policy deletes selected versions prematurely.

`deleteTemporary` must validate the configured bucket, quarantine prefix and exact non-null version, and authorize via the ledger; issue `DeleteObject` with `versionId`. Record a separate deletion attempt/state and retain the operation and selected identity. S3 deletion may report success even for an already-absent version: the recovery workflow may treat confirmed absence as idempotent success, but the public/internal method's current missing-object semantics must be explicitly tested and documented rather than silently changed. Never delete an unselected candidate until the ledger proves it is not selected and cannot be selected later; retain recurring orphan watch for late arrivals. Verified-object deletion is outside this milestone and requires a separate retention policy and role.

## 9. Configuration consolidation

**Recommendation:** use only `app.resume.storage` as the authoritative namespace, with `enabled`, `provider`, `max-file-size`, `allowed-formats`, `quarantine-prefix`, `verified-prefix`, `s3.region`, `s3.bucket`, and a `staging` section. There must be one source for each setting, including region/prefixes. Replace, don't silently merge, `nextrole.storage.s3`; reject conflicting legacy settings during a reviewed migration.

- Base defaults should remain disabled with no implicit provider. An explicit `dev` profile can opt into enabled `MEMORY` by default, requiring no AWS credentials. `test` may opt in independently. Profile-specific activation must not permit memory if `prod` or another disallowed profile is also active.
- Production must explicitly select an enabled supported provider or explicitly opt into a documented disabled feature mode; a missing/invalid provider must not silently choose memory. If product requires storage enabled in production, reject disabled mode there as well. This is a deployment decision requiring approval.
- When S3 is selected and enabled, require nonblank valid region and bucket, valid nonblank prefixes ending in `/`, and reject equal or nested prefixes in either direction. Bound allowed characters/length and ensure an opaque generated key fits S3 and schema limits. Validate positive max size no greater than 10,485,760 bytes, supported nonempty format set, staging path, concurrency, disk limit, cleanup policy, and bounded timeouts.
- Build one S3 client only for the selected provider; use the SDK default credentials provider chain and workload identity. Do not put credentials in configuration. Apply explicit connect/socket, per-attempt and total API timeouts, bounded retries, and shutdown. Test lifecycle and conflicting/mixed-profile settings. Versioning preflight is optional and is never a substitute for checking each returned version ID.
- The current S3-specific properties only reject equal prefixes and are registered conditionally; the generic properties already reject nesting. Consolidation should remove this validation drift.

## 10. Staging and cleanup

Use a configurable application-owned directory **outside** web roots and shared/public temp locations. Create a randomly named file with atomic create-new semantics, no client filename, no symlink following, restrictive access from creation, and no path traversal. On Linux use an owner-only directory and file mode (for example 0700/0600), dedicated service identity, and encrypted volume. On Windows use a dedicated directory with restrictive ACLs for the service account and administrators, no inherited broad access, reparse-point defenses, and encrypted storage such as an appropriately managed encrypted volume. Verify permissions at startup; fail closed if private staging cannot be established.

Stream in small fixed buffers, count actual bytes, reject at byte 10,485,761, calculate SHA-256 as bytes are written, close the input and staged output, then validate expected checksum and nonzero length before PUT. Do not trust `Content-Length` or buffer the whole file in heap. Document and enforce file durability/flush assumptions separately: after process or host failure the caller may need to resend input, and ephemeral local staging is not a durable queue.

Use a private **instance-local** volume, never a filesystem shared between application instances. Its durable identity is `(environment ID, instance ID, volume ID)`; provision and verify the binding so a replacement instance or reused mount cannot masquerade as an old volume. Every process that can access one volume must participate in the same authority and capacity protocol. Identity issuance, mount attestation and exclusive ownership enforcement require infrastructure/security review.

Before any file is created, atomically reserve one staging slot and enough bytes for the configured maximum document size in the environment database. Serialize admissions per instance, counting all unreleased reservations across its volumes, including expired and cleanup-pending ones, and reject if admitting one would exceed the configured 5 GiB or three operations in aggregate. Additionally respect the actual capacity and recovery state of each volume. This is a conservative full-size reservation, not a reservation based on `Content-Length`. Bind it to the authenticated owner, operation ID, instance and volume IDs, operation fencing generation and an unguessable reservation token. File contents never enter the database. Database unavailability or an uncertain reservation commit fails closed; resolve durable state before writing. Monitor actual free space, inode/file count and cleanup backlog, and reject when safety margins cannot be met. Edge request limits do not replace observed-byte counting.

Renew the two-minute initial operation lease before expiry only while legitimately active, using a short conditional transaction matching owner/operation, instance, volume, token and current generation with fresh database time after any lock wait. A failed or uncertain renewal stops the worker from starting further staging work and publication; close streams and attempt safe cleanup outside the transaction. Neither the expiry nor the failed renewal proves an already running write has stopped. A stale token or generation cannot renew, modify or release a newer reservation. A successor gets a distinct fenced claim and must not overwrite or reuse the old file or its capacity while the old writer could still run. The renewal interval and concrete shutdown/fencing mechanism remain to be approved.

On normal success, failure or cancellation, stop and close all readers and writers, delete the private file outside any database transaction, and confirm the disk space is no longer held, including by open handles or unlinked files. Only then conditionally release that exact reservation in a short transaction. On cleanup failure or unknown commit outcome, keep capacity charged, alert and retry reconciliation; do not replace the primary error. A conditional release of an older reservation cannot release any successor's reservation.

At startup or restart, keep admission closed for the instance until the coordinator has exclusive control and has established that all prior writers are terminated or otherwise physically unable to write, independently of database lease expiry. Reconcile durable reservations with a no-follow, identity-checked scan of each actual dedicated volume, including files created before a crash was recorded. Preserve reservations for live or uncertain writers, files that cannot be safely identified or deleted, and deletion whose freed space cannot be confirmed. Remove abandoned files only after physical writer exclusion and durable state establish eligibility; then confirm actual disk release and perform a fenced conditional release. Orphan files without a matching reservation must be safely accounted for or keep affected instance admission blocked until resolved; a scan or age alone is not proof of safety. If a volume is lost, inaccessible, or its identity is uncertain, fail closed until an infrastructure-reviewed procedure establishes that it cannot still be written and resolves its reservations and accounting. Do not rely on a finite grace period as proof of writer termination.

Recovery must not impersonate an expired worker. An authorized janitor acquires its own durable, fenced cleanup claim for the exact old reservation, records the old reservation identity and generation, and after physical cleanup conditionally releases only that still-matching reservation under its current cleanup claim. A concurrent successor's reservation remains separate and charged. If cleanup ownership or the release commit is uncertain, reread authoritative state and continue conservatively; the detailed claim schema and privilege boundary require review.

No filesystem or S3 I/O occurs while a database transaction is open. If a crash or database outage interrupts cleanup, preserve conservative accounting and reconcile before re-admission. Store only opaque associations, not contents or client filenames, in logs. OS deletion is not guaranteed secure erasure on SSDs, snapshots, or backups: use encrypted ephemeral storage with controlled keys and retention, and avoid backing up staging.

## 11. IAM recommendations

The contents and effective attachment of `NextRoleResumeStorageAccess` are unknown, so **no claim of coverage can be made**. Review its identity policies, bucket policy, boundaries, organization restrictions and workload role separately. Candidate least privileges, scoped to the specific bucket and prefixes:

| Action | Use | Recommendation |
|---|---|---|
| `s3:PutObject` | Quarantine PUT and verified copy destination | Required for each writer's destination prefix; avoid ACL permissions. |
| `s3:GetObjectVersion` | Exact-version GET/HEAD and copy source | Required for authorized source prefixes. |
| `s3:GetObject` | Current-key HEAD during reconciliation | Required only for that selected reconciliation approach; never use current as a substitute for a recorded version. |
| `s3:DeleteObjectVersion` | Exact quarantine/orphan version cleanup | Required for cleanup role on allowed prefixes; verified orphan cleanup needs separately scoped authority and must protect selected objects. |
| `s3:DeleteObject` | Delete without version ID | Unnecessary for the proposed exact-version cleanup; deny/omit to avoid unintended delete markers. |
| `s3:GetBucketVersioning` | Optional versioning preflight | Optional bucket-level diagnostic; per-response version checks remain mandatory. |
| `s3:ListBucket` | Ordinary key listing | Not required for the proposed key-known flow; grant only if a chosen inventory mechanism needs it. |
| `s3:ListBucketVersions` | Enumerate versions/delete markers for ambiguous keys and late orphans | Required for that reconciliation/sweeper approach; scope bucket/prefix conditions where supported and verify effective IAM behavior. Alternative inventory must provide equivalent coverage. |

Use workload roles and separate quarantine writer, scanner/reader, promotion writer, and cleanup responsibilities as feasible. Validate TLS and bucket policy externally. SSE-S3 is assumed; a future switch to SSE-KMS introduces additional key-policy/permissions work. Do not grant public access, log credentials or object identities, or grant ordinary writers broad deletion. `spring.jpa.show-sql: true` in `application.yaml` is a privacy risk as sensitive metadata grows; review before launch.

## 12. Failure and recovery matrix

| Scenario | Observable state | Retry safety | Recovery action | Manual intervention |
|---|---|---|---|---|
| PUT succeeds, DB commit fails | Attempt is sending/uncertain; object may exist | No same-key blind retry | Reconcile attempt, verify exact version, fenced commit or orphan it | If DB cannot recover, evidence is ambiguous, or deadline exceeded |
| PUT response lost | Sending attempt; caller sees unavailable | Old request may still complete | Inspect key; if unresolved isolate key, use new attempt only under ledger control; keep watching | If safe evidence/cleanup cannot be established |
| Crash during staging | Partial private file and charged reservation may remain | Retry only with separately admitted capacity; expiry does not prove the old writer stopped | Prove writer exclusion, reconcile the local volume, delete safely and confirm freed space before fenced release | If writer state, volume identity, permissions or cleanup cannot be resolved |
| Crash during upload | Attempt marked sending; remote effect unknown | Never assume no effect | Reconcile or isolate old key; monitor late versions | If version identity or writer exclusivity is uncertain |
| Concurrent duplicate operation ID | Unique reservation and one live claim | No second active same-intent attempt | Owner-scoped conflict/pending; later use `find*`; foreign owner gets not-found | No, unless stuck |
| Copy succeeds, DB update fails | Promotion attempt uncertain; verified object may exist | No same-key blind copy retry | Exact candidate verification and fenced commit, or orphan cleanup | If ambiguous or cleanup permissions unavailable |
| Source version missing | Exact GET/HEAD/COPY fails or is ambiguous | Do not substitute latest | Confirm authorization and exact source; fail closed, investigate integrity | Usually, if expected source is permanently missing |
| Versioning suspended | Preflight may report suspended; operation can still race with configuration change | Do not publish without valid returned version | Stop writes, record incident, reconcile any null-version effect | Yes: restore configuration and investigate |
| Missing/literal `null` version ID | PUT/COPY response lacks acceptable ID; object may exist | Do not repeat blindly | Record uncertain/configuration failure, inspect versions and isolate affected key | Yes if evidence cannot identify a safe exact version |
| Database unavailable | No reservation, claim or fenced completion possible | No new external effects; in-flight effects may be uncertain | Fail closed; reconcile persisted attempts after recovery | If outage or recovery backlog persists |
| Staging disk full | Staging incomplete or reservation rejected | Safe before remote send | Close streams, clean partial file, retry after capacity recovers | If capacity/cleanup remains blocked |
| Cleanup fails | File or exact orphan remains; cleanup attempt recorded | Retry exact cleanup; never delete selected version | Backoff, metrics and alert; continue scoped sweeps | Yes after retry threshold or access failure |
| AWS throttling | SDK/service throttle or timeout | Known no-effect failures can retry; uncertain effects need isolation/reconciliation | Bounded exponential backoff with jitter and attempt ledger | If sustained or recovery cannot progress |

## 13. Future migration proposal

V8 now creates the operation and attempt tables. The historical schema below is a design sketch, not the authoritative V8 definition or SQL to execute. Any later migration must leave V8 unchanged and reconcile the actual schema with the approved tombstone and reservation design.

### `storage_operations`

| Column | PostgreSQL type | Rule |
|---|---|---|
| `operation_id` | `uuid` | Primary key, unique across types within the environment, never reused there. |
| `owner_id` | `uuid` | Not null; FK to `identity_users(id)` with `ON DELETE RESTRICT` pending privacy/retention design. |
| `operation_type` | `varchar(16)` | Not null; check `UPLOAD` or `PROMOTION`. |
| `status` | `varchar(32)` | Not null; check values in section 5. |
| `request_fingerprint` | `char(64)` | Not null; canonical server-generated intent fingerprint, not a substitute for field/owner checks. |
| `format` | `varchar(8)` | Not null; check `PDF` or `DOCX`. |
| `expected_checksum`, `actual_checksum` | `varchar(64)` | Nullable until applicable; if present check lowercase hexadecimal SHA-256. |
| `size_bytes` | `bigint` | Nullable until staged; if present check 1 through 10485760. |
| `source_bucket`, `source_key`, `source_version_id` | `varchar(255)`, `varchar(1024)`, `varchar(1024)` | All null for upload; all nonblank for promotion, version not literal `null`. Validate allowed bucket/prefix in service. |
| `selected_attempt_id` | `uuid` | Null until completion; composite FK `(operation_id, selected_attempt_id)` to the attempt's `(operation_id, attempt_id)`. |
| `result_bucket`, `result_key`, `result_version_id` | `varchar(255)`, `varchar(1024)`, `varchar(1024)` | All null until completion, then all nonblank, version not literal `null`; immutable after selection. |
| `generation` | `bigint` | Not null default 0; nonnegative fencing generation. |
| `lease_token`, `lease_until` | `uuid`, `timestamptz` | Nullable together; required for a live claim, updated only conditionally. |
| `expires_at`, `next_reconcile_at` | `timestamptz` | Expiry not null; next reconciliation nullable. |
| `failure_code` | `varchar(64)` | Nullable safe internal code, never raw exception text. |
| `created_at`, `updated_at` | `timestamptz` | Not null, audited. |

Checks must enforce all-or-none source/result identities, completed status requiring selected attempt, result identity, checksum and size, non-completed status not exposing a selected result, and paired lease fields. Use transactional conditional updates for transition validity and immutable fields; checks alone do not enforce legal transitions. To prevent a selected result from disagreeing with its attempt, either normalize result identity exclusively into the selected attempt, or add appropriate composite FK/transactional enforcement and tests. Prefer normalization if it simplifies this invariant.

### `storage_operation_attempts`

| Column | PostgreSQL type | Rule |
|---|---|---|
| `attempt_id` | `uuid` | Primary key. |
| `operation_id` | `uuid` | Not null; FK to `storage_operations(operation_id)` with `ON DELETE RESTRICT`; unique pair `(operation_id, attempt_id)` for selected-attempt FK. |
| `generation` | `bigint` | Not null, nonnegative; records claim generation. |
| `destination_bucket`, `destination_key` | `varchar(255)`, `varchar(1024)` | Not null; unique pair across attempts; immutable and never reused. |
| `state` | `varchar(32)` | Not null; checked values such as `PREPARED`, `SENDING`, `OBSERVED`, `SELECTED`, `ORPHAN_WATCH`, `CLEANED`. State transitions are transactional. |
| `observed_version_id` | `varchar(1024)` | Nullable until observed; if present nonblank and not literal `null`. More than one observed version per key requires an incident/inventory record, not overwriting this field. |
| `observed_size_bytes`, `observed_checksum` | `bigint`, `varchar(64)` | Nullable until observed; same bounds/format checks as operation metadata. |
| `sent_at`, `created_at`, `updated_at`, `next_cleanup_at` | `timestamptz` | Audit and recovery scheduling. |
| `failure_code` | `varchar(64)` | Nullable sanitized classification. |

Add a partial unique index on `storage_operation_attempts(operation_id)` where `state = 'SELECTED'`, plus indexes on `(status, next_reconcile_at)`, `(state, next_cleanup_at)` and `(owner_id, created_at)` for the worker and owner audit listing. Create the circular selected-attempt FK after both tables. Validate UUID version and exact identity semantics in application code. If version enumeration is used, add a separate attempt-version inventory table with unique `(attempt_id, version_id)` and exact cleanup status; a single `observed_version_id` cannot represent multiple versions or delete markers.

Retain permanent operation-ID tombstones even after objects and detailed personal metadata are deleted. The `owner_id` FK and permanent retention may conflict with account deletion/privacy requirements: approve a pseudonymized/minimal tombstone and deletion process before implementation; do not assume a UUID is anonymous. Protect audit data and constrain access.

For `resume_versions`, add a future exact storage bucket and version ID, or an immutable FK to an appropriate completed selected object record, in a separately reviewed migration. Populate only from a successfully committed, owner-authorized and scan-approved result in the version-creation transaction, never from client input. Existing rows cannot be assigned invented version IDs; define a nullable/backfill and validation rollout first. Existing `updatable = false` mappings and processing transitions also need deliberate redesign.

## 14. Testing strategy

| Test layer | Required evidence and limitations |
|---|---|
| Unit / controlled fake S3 client | Count limit, limit+1, empty input, checksum mismatch, partial reads/close failures, bounded staging cleanup; exact request IDs/version and source encoding; failure-code mapping; missing/`null` versions; duplicate and ambiguous response handling; no payload/secret leakage. Inject crashes and delayed stale successes. |
| H2 | Fast binding, service wiring, common state and owner checks. Not proof of PostgreSQL locking, indexes or SQL behavior. |
| Real PostgreSQL integration | Atomic environment-scoped reservation; concurrent duplicate requests and promotion; row locks, lease expiry/fencing, unique selected winner, commit failure, restart recovery, operation-ID non-reuse and constraint enforcement. Use dedicated isolated test databases; do not claim these passed without running them. |
| S3 emulator | Exercise adapter serialization, exact version reads, metadata, copy and deletion, staging, restart and reconciliation where supported. Verify emulator feature gaps and do not infer real AWS IAM, retry, versioning or conditional semantics. |
| Authorized real AWS contract tests | Only with explicit separate approval and isolated disposable resources: verify versioning, checksum encoding, conditional writes, copy behavior, exact-version deletion, IAM, encryption, retry and lost-ack behavior. Never use real user documents. |

Across layers test disabled/mixed profile fail-closed behavior, stream closure, worker crash after S3 success before DB commit, false-negative HEAD followed by late completion, multiple versions, non-selected object inaccessibility, disk pressure, lease races, deletion retry, and cleanup alerts. Tests must ensure neither adapter nor fake treats S3 current/latest as the already-recorded version.

## 15. Implementation roadmap

1. Approve privacy, retention, authorization, timeout and orphan-handling decisions; inspect effective infrastructure separately.
2. Consolidate configuration and startup validation; preserve disabled/no-credentials local startup and add profile tests.
3. Add a new reviewed migration and owner-scoped reservation/attempt services with PostgreSQL concurrency tests; introduce no upload API yet.
4. Implement bounded private staging and recovery with unit/OS-specific tests.
5. Implement the S3 adapter and conservative error mapping using exact versions, explicit timeouts, unique physical attempt keys and controlled-fake tests.
6. Implement durable reconciliation and cleanup; exercise crash windows and emulator limitations.
7. Separately design scanner integration, persisted resume-version identity, authorization, and upload/download workflow; do not expose unscanned content.
8. Run separately authorized real-AWS contract tests before production rollout; monitor orphan backlog and drift.

## 16. Open decisions and risks

1. Approve account-deletion/privacy treatment, tombstone linkability and the identity/FK retention approach.
2. Design reconciliation for unique per-attempt keys and the accepted **logical** single publication with possible physical orphans; S3 and PostgreSQL cannot provide a cross-system exactly-once write.
3. Approve who is allowed to create operations, initiate retries, scan, promote, reconcile, delete quarantine and clean verified orphans, including whether distinct operation IDs may promote the same source.
4. Define reservation expiry, lease and retry durations, scan validity, orphan watch/retention, cleanup escalation and acceptable storage costs. No finite waiting interval alone proves a remote request cannot still complete.
5. Approve instance/volume identity, physical writer exclusion, Windows ACL and Linux deployment mechanisms, encryption/key management, free-space margins, crash cleanup implementation, and operational owners.
6. Decide production disabled-mode policy, configuration migration/deprecation and required startup diagnostics.
7. Review actual IAM policy and effective attachment, bucket/versioning/encryption/TLS settings and SDK/AWS behavior through separately authorized investigation.
8. Decide the future `ResumeVersion` exact-identity representation and lifecycle transitions; scan result persistence and revocation must bind to an exact version.
9. Define how unresolved multiple versions, null-version objects, loss of version-list permission, or externally written objects are contained and escalated without selecting the latest.
