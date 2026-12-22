# ADR-009: Storage operation reliability, retention and recovery policies

## Status

Accepted; amended to scope uniqueness per environment and settle staging, lost-response and publication rules. This record approves policies for future implementation; it does not assert that they are implemented or operationally validated.

## Context

Private resume storage spans PostgreSQL and S3 without a shared atomic transaction. A request to S3 may succeed after a response is lost or a worker's database lease expires. Retries can therefore produce late objects or multiple physical versions, while resumes and their metadata require owner authorization, privacy, and separate lifecycle controls.

The [resume storage reliability design](../resume-storage-reliability-design.md) proposes operation reservations, per-attempt keys, fenced publication, staging, and reconciliation. This ADR records the approved policy decisions; remaining schema, deployment, privacy, and operational details require separate review. It builds on [ADR-004](004-private-document-storage.md).

## Decision

### Publication and exact versions

Guarantee **at most one logically published result per operation**, not exactly one physical S3 object. Every physical attempt has a durable attempt identity and a different server-generated destination key. Publication requires a fenced PostgreSQL commit selecting one exact S3 version. Exact version IDs are mandatory: reject missing, blank, or literal `null` version IDs and treat an uncertain remote outcome as requiring reconciliation.

When the database is unavailable, do not start new external writes or make publication decisions. Previously started S3 requests may still complete. Unselected objects remain private and must never be served or parsed. Resume readiness, malware scanning, parsing, activation, and download authorization are separate lifecycle concerns.

### Operation IDs and retention

Each environment has its own PostgreSQL authority, separate from development, staging and production authorities in other environments. Operation IDs must never be reused within an environment, across all of its deployments and operation types. There is no global uniqueness guarantee across environments. Retain a minimal permanent tombstone to prevent reuse, without unnecessarily retaining identifiable personal data. Full personal operation metadata must not be retained indefinitely solely to preserve uniqueness; detailed operation and attempt records may be deleted or minimized under an approved retention policy. The guarantee depends on controlled writers, verified historical coverage and durable authority history.

Account deletion must remove or pseudonymize personal information where legally appropriate. The precise retention period and legally compliant deletion workflow require separate privacy review. A UUID is not assumed to be anonymous, and this policy alone does not establish compliance with India's Digital Personal Data Protection requirements.

### Lost creation responses

Use the temporary owner-scoped client-generated idempotency mapping described in the [decision review](../storage-tombstone-design.md#2--lost-operation-creation-response). In the environment authority, create the mapping, operation and permanent ID tombstone atomically. Authenticate and authorize every recovery; possession of the key is never authorization. If a mapping has expired or been deleted, recovery returns a non-disclosing unavailable result and never creates an operation. A separate explicit new request with a fresh key may create a duplicate logical operation. Product and privacy/legal must approve the mapping's retention window and deletion policy; the permanent tombstone does not expire with it.

### Worker leases

The initial worker lease duration is **2 minutes**, renewable while a worker is legitimately active. Use PostgreSQL/database time for lease expiry and comparisons, monotonically increasing fencing generations, and conditional state transitions. A stale worker must not authorize publication after losing its claim.

For publication, acquire the operation row lock, then check state, token, generation, attempt eligibility and an unexpired lease against fresh database wall-clock time; recheck them in the final conditional mutation under that lock. A successful live fenced mutation is the authorization decision, conditional on its transaction committing. The lock remains held until commit or rollback, preventing a newer claim in between. Commit is the publication and visibility point; it may occur after the lease timestamp if the mutation was authorized while live and the lock was continuously held. A worker that acquires the lock after expiry cannot authorize publication. A rollback publishes nothing, and an uncertain commit must be resolved from authoritative committed state. No S3, filesystem or other network I/O occurs inside this transaction.

Lease expiry does not cancel an in-flight S3 request. Never retry an ambiguous S3 write using the same physical attempt key. The renewal interval and exact retry mechanics remain implementation decisions; neither a lease nor a timeout proves that the remote request has stopped.

### Staging capacity

Approved initial limits are **5 GiB staging disk quota** and **3 concurrent staging operations per application instance**, with the existing **10 MiB (10,485,760-byte)** maximum per document. Reserve capacity before staging and reject new work safely if concurrency or disk capacity is unavailable. Enforce the size limit by counting observed bytes independently of request `Content-Length`. Monitor disk capacity, free space, file count, and cleanup backlog.

Use private instance-local staging volumes, never a filesystem shared between application instances. Identify each volume by environment ID, instance ID and volume ID; coordinate every process that can access it. Durable database reservations, not process-local counters, enforce the limits in aggregate per instance even if it has multiple volumes. Bind each reservation to the authenticated owner, operation ID, instance, volume and fencing generation; transitions use database time and conditional token/generation checks. Reserve capacity before writing and fail closed for new reservations when the database is unavailable.

Restart admission remains closed until durable reservations are reconciled with actual files and old writers are proven unable to write. Lease expiry alone never proves a writer has stopped. Retain capacity for uncertain or undeleted files and potentially open writers; reclaim it only after safe cleanup and confirmed release of disk consumption, using a fenced durable transition. Unknown files or uncertain writer state block affected capacity or the volume until resolved. The [staging recovery design](../resume-storage-reliability-design.md#10-staging-and-cleanup) specifies the required safeguards. These defaults are not evidence that production capacity has been validated.

### Orphan detection and cleanup

Reconciliation must identify late writes and multiple S3 versions and must never select a version merely because it is the latest. Never delete an object that is selected or could still become selected. Automatically clean up an orphan only when durable ledger state proves it is neither selected nor eligible for selection.

If the outcome or eligibility is ambiguous, preserve the object and evidence, alert, and require manual investigation and resolution. A timeout or fixed waiting period is not proof that an S3 request has stopped. Unresolved orphan incidents must remain visible until resolved.

## Alternatives considered

- Reuse operation IDs after expiry or deletion, or retain full personal records indefinitely to enforce uniqueness. Both conflict with the approved uniqueness and data-minimization requirements.
- Treat lease expiry or a fixed waiting period as cancellation of an S3 request. This cannot prevent late writes.
- Use a single destination key for ambiguous retries, or select the latest S3 version during recovery. Either can obscure which physical result is authorized.
- Automatically delete every old unselected object. Age alone does not establish that an object can no longer be selected.
- Rely only on process-local staging limits or lease expiry to reclaim disk. Neither accounts safely for crashed or stalled writers and leftover files.

## Consequences

The implementation needs durable per-environment reservation and minimal tombstone enforcement, conditional fenced publication, unique physical attempt keys, exact-version tracking, private staging capacity coordination, and persistent reconciliation and incident visibility. Physical orphans may exist even when logical publication is unique. Cleanup requires durable proof of ineligibility; unresolved cases require operational attention.

The permanent tombstone must survive detailed-record minimization or deletion without allowing operation ID reuse. The storage and privacy designs must jointly address account deletion and any remaining linkability. No existing source code, configuration, migration, or AWS resource is changed by this decision.

## Implementation implications

- Enforce and test a two-minute, database-time lease with renewable claims, fencing generations, and conditional publication; do not infer S3 cancellation from claim loss.
- Reserve staging capacity durably across every process accessing an instance-local volume; verify both the 5 GiB quota and three-operation limit, the 10 MiB observed-byte threshold, restart reconciliation and safe rejection.
- Preserve enough durable attempt and version evidence to identify late or multiple writes and prove cleanup eligibility. Reconcile against exact versions; never substitute latest for a recorded version.
- Fail closed when PostgreSQL is unavailable for new writes or publication; explicitly reconcile effects of requests already in flight.
- Add operational alerts and a durable unresolved-incident path. Test privacy-preserving retention and tombstone enforcement before deleting or minimizing detailed records.

## Unresolved follow-up decisions

- Retry-mapping and detailed-record retention periods, tombstone representation and linkability, legal basis, account-deletion workflow, and the relationship between deletion and unresolved recovery evidence.
- Lease renewal interval, attempt and reservation expiry, retry/backoff limits, recovery scheduling, and incident escalation ownership.
- Concrete staging coordination and proof-of-writer-termination mechanisms, instance/volume identity lifecycle, free-space safety margins, encryption and key management, and validation of initial capacity against production workload.
- The schema and implementation for reservation, attempt/version inventory, cleanup eligibility and evidence; how to resolve ambiguous or multiple-version cases safely.
- Effective IAM permissions, bucket configuration verification, worker responsibilities, scan validity, resume-version identity persistence, and download authorization.

## Trade-offs

Permanent minimal tombstones preserve non-reuse while limiting retained personal data, but require careful privacy and deletion design. Database fencing prevents stale logical publication, not late S3 effects; unique attempt keys and manual handling of ambiguous cases add storage and operational cost. Conservative cleanup favors safety and evidence over immediate reclamation.
