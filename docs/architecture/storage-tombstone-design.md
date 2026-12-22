# Storage operation and destination-key tombstone design

**Status:** Proposed for review, not approved or implemented. [ADR-009](adr/009-storage-operation-reliability.md) remains authoritative; this proposal does not resolve its privacy, retention, recovery, or deployment decisions.

## 1. Executive summary

Use two append-only PostgreSQL registries: one reserves each logical operation UUID, and one reserves each physical destination key. An operation's detailed row and its attempts refer to the registries, but the registries do not refer back to personal details. Controlled database write paths must insert each registry entry and its first detailed row in the same transaction. A committed registry entry is never deleted, changed, or reused, even after detailed records are removed.

The proposed key registry reserves the **exact key globally across buckets**, which is stronger than V8's bucket/key uniqueness. The registry need not retain the bucket, operation, attempt, generation, version, checksum, or owner forever. Its exact key still may be linkable and requires privacy review. Global scope, legacy compatibility, deletion controls, and the proposed write-path restrictions require approval.

The guarantees are prospective and conditional on all writers using the same protected, durable registry and on successful recovery of registry history. They cannot reconstruct IDs or keys already deleted from V8 or used outside the ledger. A registry is not authorization, proof of a safe remote outcome, or permission to delete recovery evidence.

## 2. Existing V8 limitations

V8's `storage_operations.operation_id` primary key and `storage_operation_attempts` unique `(destination_bucket, destination_key)` constraint protect only existing rows. Deleting details releases those values. `owner_id` is non-null and references `identity_users` with `ON DELETE RESTRICT`; retaining the entire operation indefinitely therefore retains an ownership link and can block account deletion. The selected-attempt composite foreign key and attempt-to-operation foreign key form a cycle with `ON DELETE RESTRICT`; completed details cannot simply be deleted in either order.

V8 stores an exact selected result through its selected attempt and limits one selected attempt per operation. It has no permanent registries, no automatic retention workflow, and no separate inventory of multiple versions. The current entity/repository layer persists and retrieves details but does not implement reservation, fencing, or deletion. The in-memory adapter's process-local identity tracking is not durable.

The existing design's V8 references in its historical proposal predate the current migration. This document proposes a later migration; it does not change V8 or assert that V8 has been validated against PostgreSQL.

## 3. Proposed logical schema

| Registry | Permanent content | Purpose |
|---|---|---|
| `storage_operation_ids` | `operation_id` UUID only | Reserve the exact operation ID across owners and operation types. |
| `storage_destination_keys` | Exact destination key only | Reserve each key across all buckets and attempts. |

No permanent owner, intent fingerprint, format, checksum, filename, content, source, bucket, attempt ID, generation, timestamp, or version is proposed. Detailed tables retain what authorization, lease handling, exact-version publication, and recovery need until an approved deletion or minimization decision. In particular, do not erase unresolved evidence merely to minimize these registries.

Illustrative PostgreSQL SQL, **not an executable migration**:

```sql
CREATE TABLE storage_operation_ids (
    operation_id uuid PRIMARY KEY
);

CREATE TABLE storage_destination_keys (
    destination_key text COLLATE "C" PRIMARY KEY,
    CONSTRAINT storage_key_bytes CHECK (
        octet_length(destination_key) BETWEEN 1 AND 1024
    )
);

ALTER TABLE storage_operations
    ADD CONSTRAINT fk_operation_id_registry
    FOREIGN KEY (operation_id)
    REFERENCES storage_operation_ids (operation_id) ON DELETE RESTRICT;

ALTER TABLE storage_operation_attempts
    ADD CONSTRAINT fk_attempt_key_registry
    FOREIGN KEY (destination_key)
    REFERENCES storage_destination_keys (destination_key) ON DELETE RESTRICT;
```

The byte bound accommodates S3's maximum key length and avoids treating a 1,024-character V8 value as necessarily 1,024 bytes. The deterministic `C` collation is proposed to compare case-sensitive key text without locale-dependent equivalence; the implementation must verify exact UTF-8 byte equality, index-size limits, collation compatibility for the foreign key, and the target PostgreSQL encoding/version. New keys should use a bounded, opaque, server-generated ASCII format under the configured prefix, with no personal information. A legacy key that cannot be represented or indexed must block migration pending review, not be truncated or normalized.

These foreign keys ensure that live detailed rows have registry parents, but **do not by themselves prevent** recreating a deleted detail against an existing parent. Before enabling writes, revoke direct insert/update/delete/truncate privileges on the registries and detailed tables from runtime roles and expose narrowly scoped, reviewed database routines that enforce the protocols below. The routine creating a detail must require a **newly inserted** corresponding registry row in the same transaction; it must never accept an existing registry entry as authority to recreate details. The key-allocation routine does the same for an attempt. Constraints plus those mandatory write paths, not foreign keys alone, prevent reuse after detail deletion. Equivalent database-enforced controls may be considered during review.

Protect registry rows from update, delete, and truncate, including through other application roles, bulk paths, cascading actions, and deployment tools. Use a separate owner/migration role, least-privilege runtime roles, audited administrative access, safe function ownership and search paths, and an append-only defense such as restrictive privileges and reviewed triggers where appropriate. Database owners, superusers, restore procedures, or an operator able to disable controls remain trusted; no SQL constraint can guarantee permanence against a privileged administrator or lost backups.

## 4. Operation-ID lifecycle

1. Authenticate the caller; derive ownership from the current authenticated identity, never from a trusted public `owner_id`. In one transaction insert the new UUID into `storage_operation_ids` and create `storage_operations` with its owner and immutable intent. A uniqueness conflict never creates a second detailed row.
2. On conflict, use a separate owner-scoped lookup of the detailed row. Same owner and the same authoritative intent fields **and** server-generated fingerprint may receive the existing pending or completed result. Same owner with different intent is a conflict. The fingerprint alone is neither authorization nor proof of equality.
3. If no owner-scoped detailed row exists, return the same not-found behavior whether the operation is absent, belongs to another owner, or has only a tombstone. Do not query or expose another owner's intent or report why no detail was returned. If details were deleted, the system cannot establish owner or intent and must not recreate them or promise an idempotent result; a new operation requires a new ID and a fresh authorized request.
4. Once details are eligible for removal under a separately approved policy, remove or pseudonymize personal information in details while keeping the UUID-only registry row. No owner FK is needed in the permanent registry. A UUID or pseudonym can remain linkable; neither is presumed anonymous.

For a caller-supplied ID, a successful first reservation necessarily differs from a rejection for an already-reserved ID, so a create endpoint cannot hide the distinction between *unused* and *reserved* IDs while also accepting unused IDs. Uniform not-found handling above applies to lookup/conflict resolution, not to that inherent create-time oracle; response timing can also leak information. Prefer server-issued unpredictable IDs and a separately reviewed creation/retry protocol with rate limits and authorization; decide explicitly whether client-chosen IDs are permitted. Do not present uniform error wording as a complete existence-oracle defense.

## 5. Destination-key lifecycle

When a worker legitimately claims an operation, allocate a new attempt UUID and opaque destination key. Under the operation row lock and live fencing claim, insert the key registry entry and the corresponding attempt, including its operation, generation, destination bucket, and key, in one transaction. Commit before any S3 request. A key collision fails allocation; choose a fresh candidate in a new valid claim transaction. Do not perform remote I/O on an uncommitted allocation or after an unknown commit result without resolving it.

Each later physical attempt gets a new registry entry and different key, including after a known failure. A failed, ambiguous, completed, expired, or deleted attempt never releases its key. A timeout or expired lease does not prove a remote request stopped; ambiguous attempts remain recorded and under reconciliation or orphan watch as appropriate. Never select the latest version merely because it is latest, and never retry an ambiguous physical write using its original key.

Registry rows intentionally do not associate a key with its operation or generation after detail deletion. That association and exact bucket/version evidence remain in detailed records while needed for recovery, authorization, selection, and retention. Deleting a detailed attempt must never permit a new attempt with its reserved key: the controlled insertion routine must require a successful **new** registry insert, not just an existing FK target.

## 6. Transactions, concurrency, and recovery

- **Atomic reservation:** registry insertion and first detail insertion commit or roll back together. The unique primary key serializes concurrent duplicate IDs. On conflict, end or roll back the failed transaction before owner-scoped resolution; never catch a PostgreSQL constraint violation and continue in an aborted transaction. Handle serialization failures/deadlocks explicitly.
- **Atomic claim and allocation:** acquire the operation row lock, check allowed state and deadline using database time, advance generation, generate a fresh lease token, and insert a fresh key reservation and matching-generation attempt in the same transaction. Concurrent workers cannot both acquire the same live claim. Do not hold locks over external I/O.
- **Fenced work:** renewal and transitions check operation ID, state, token, generation, and unexpired database-time lease. A two-minute initial lease is renewable under ADR-009; no renewal interval is selected here. A later generation fences logical publication, not an already-sent request. Completion selects one persisted same-operation, current-generation attempt with an exact valid version through a fenced transaction; the existing selected-attempt constraint and partial unique index are complementary safeguards.
- **Rollback versus uncertain commit:** a transaction that definitively rolls back leaves neither registry entry nor detail; no external write may have begun, so the candidate is not a used destination. A lost acknowledgement makes commit outcome unknown: query durable state and resolve the claim before proceeding. A process crash after commit leaves both reservation and attempt for recovery, not an available key.
- **Availability and durability:** database unavailability prevents new reservations, claims, new external writes, and publication decisions. Previously started requests may still complete. Lease expiry, operation expiry, failure, and deletion of details never release registry entries. Protect backups, replicas, point-in-time recovery, failover, and disaster-recovery procedures against loss or divergence of committed registry entries; restore to an earlier point without reconciling all subsequently reserved IDs and keys invalidates the guarantee. During uncertain recovery freeze writes until authoritative history is restored or a separately approved safe namespace strategy is established.

Primary keys, foreign keys, transaction atomicity, and privileges provide database-enforced pieces. Canonical intent comparison, authorized owner handling, legitimate claims, the order before external I/O, safe deletion eligibility, and response behavior require enforced routines and application protocols. Neither a UUID collision probability nor a lease timeout is the guarantee.

## 7. Relationship to state and retention

`RESERVED`, `IN_PROGRESS`, `FAILED_RETRYABLE`, `RECONCILIATION_REQUIRED`, `COMPLETED`, `FAILED_FINAL`, and `EXPIRED` details all retain their operation registry entry. Each attempt's key is independently retained regardless of attempt state. A selected attempt remains associated with the completed operation and exact version as long as needed for authorized use and lifecycle management; no tombstone authorizes serving or parsing an object.

Do not delete or minimize records needed for unresolved remote effects, potentially late writes, orphan watch, incident investigation, or an eligible selected result. Cleanup is allowed only when durable ledger state proves an object is not selected and cannot become selected; ambiguity requires preserving evidence and manual resolution. Once all relevant legal, privacy, authorization, object lifecycle, and recovery obligations permit removal, delete or minimize detailed data under a reviewed transaction, retaining both registries. A permanent tombstone alone does not provide evidence for recovery.

V8's two `ON DELETE RESTRICT` foreign keys block deleting a completed operation and its selected attempt even within one ordinary transaction. A later migration could replace the circular constraints with carefully reviewed `DEFERRABLE INITIALLY DEFERRED` `NO ACTION` foreign keys, preserving same-operation and selected-state checks, so a controlled transaction can delete eligible attempts and operation together, with constraints checked at commit. Validate generated-column compatibility, all concurrent readers/writers, and PostgreSQL behavior before choosing this option. Alternatively design another explicitly reviewed deletion mechanism. Do not temporarily falsify completion state, silently disable constraints, or cascade-delete recovery evidence.

Tombstones exclude direct owner identity and intent, which supports ADR-009's data-minimization goal but does not establish anonymity or legal compliance. Exact keys, especially historical keys containing client information or stable identifiers, can remain personal or linkable. Inventory them before permanent retention. Account-deletion handling, legal basis, applicable retention periods, backups, logs, access control, and any pseudonymization remain privacy/legal decisions; no retention period is proposed. If an exact historic key is unacceptable to retain, review a collision-safe alternative and its operational/key-management implications before accepting the design.

## 8. Migration from V8

1. Inventory all writers, databases, buckets, existing and previously deleted operations/attempts, external objects, backups, and historical key sources. Establish the authoritative registry scope and whether history is complete. Any previously deleted or untracked identifier cannot be recovered from V8 alone; reconstruct from trustworthy records or explicitly document and approve the resulting coverage gap. No migration can retroactively prove global non-reuse from missing history.
2. Quiesce storage allocation and all old writers, including background jobs and other application instances, for a conservative cutover. Confirm no writes continue while inventory, backfill, validation, constraints, permissions, and new writer activation occur. This coordinated write outage is recommended; the entire application need not necessarily be unavailable. A no-downtime expand/contract rollout requires separately reviewed dual-write compatibility, barriers, and proof that old writers cannot bypass the registry.
3. Create empty registries in a new migration; never edit V8. Check for duplicate operation IDs across all data sources and duplicate **key text across buckets** as well as bucket/key pairs. V8's current constraints cover only live operations and live bucket/key pairs. Detect incompatible encodings, empty or oversized keys, unsafe index widths, and sensitive historical key material. Do not silently deduplicate conflicting histories or transform keys; stop for explicit resolution. Confirm whether same key in multiple buckets is a genuine historic reuse and how to remediate without asserting an impossible past guarantee.
4. Backfill all provably known operation IDs and keys, including valid historical records not present in the two V8 tables, then verify counts, membership, exact comparisons, and referential integrity. Add registry foreign keys and enforce append-only permissions and controlled insert paths. Plan and validate replacement of V8's circular deletion constraints separately, as described above. Keep selected-attempt integrity intact.
5. Deploy registry-aware writers, disable all bypassing paths, verify permissions and transactional behavior, and resume writes only after the cutover barrier. Rollback of application binaries must not restore old writers that can bypass the registry. A rollback must preserve every registry entry already committed and must never drop or truncate registries; if that cannot be guaranteed, stop writes and roll forward or use a reviewed recovery procedure. Registry data survives application rollback.

The migration may need locks and table scans, depending on size, indexes, PostgreSQL version, and constraint-validation method. Estimate and rehearse timing separately. An online implementation is possible in principle but is not assumed safe or required by this proposal.

## 9. Database compatibility and validation

PostgreSQL primary keys, foreign keys, transactions, locks, constraints, permissions, and controlled routines can enforce the stated database-side pieces. `COLLATE "C"`, `octet_length`, deferred constraints, permission/routine details, conflict handling, lock semantics, and generated-column interactions are PostgreSQL-specific or version-dependent. Verify exact DDL, index widths, transaction isolation, owner privileges, and commit behavior in a later separately authorized PostgreSQL validation.

H2 can exercise compatible service behavior, basic uniqueness, owner isolation, retries, and rollback scenarios using an appropriate test schema. It does not prove PostgreSQL migration execution, collations, generated-column foreign keys, row-locking, concurrent insertion behavior, deferred constraints, or privileges. PostgreSQL validation is deferred; no PostgreSQL test infrastructure is proposed or requested here.

## 10. Alternatives and trade-offs

- **Keep all V8 rows forever:** simple live-row uniqueness, but retains owner links and detailed personal data, conflicts with minimization goals, and can obstruct account deletion.
- **Reserve only `(bucket, key)`:** matches S3 object location and V8 but permits the same key in another bucket. The proposed global key rule is stronger; its impact on legacy data and bucket migrations requires approval.
- **Permanent registry containing owner, intent, attempt, and generation:** can retain more retry/recovery context, but creates long-lived links not needed for uniqueness. Keep such data in separately governed detailed records instead.
- **Hash keys instead of storing exact text:** reduces exposure only under additional assumptions and still permits linkability. Digest collision handling must be conservative and cannot simply treat a digest as an exact identity; key rotation and historical lookup introduce further risks. Exact registry keys provide straightforward equality but require privacy review.
- **Random IDs/keys without a registry:** extremely low collision probability is not permanent non-reuse, especially after deletion, restore, or alternate writers.
- **FKs without protected insert routines:** ensure a tombstone exists but allow a deleted detail to be recreated against it. They do not satisfy the non-reuse requirement.

## 11. Open decisions requiring approval

1. Global exact-key uniqueness across buckets and deployments, the authoritative database boundary, namespace ownership, and treatment of historical conflicts or missing history.
2. Privacy/legal basis for permanent exact keys and UUIDs, linkability, sensitive legacy keys, account deletion, backup retention, and periods for detailed records. Decide whether minimization without deletion is ever necessary for unresolved evidence.
3. Controlled database routines versus another demonstrably equivalent enforcement mechanism; role ownership, administrative break-glass procedures, auditing, and protections against bypass.
4. Safe deletion of cyclic V8 details, deferred-constraint feasibility, eligibility criteria, and preservation of selected results and unresolved incidents.
5. Creation/retry API and existence-oracle trade-offs, authoritative immutable intent fields, and behavior once owner-scoped details are gone.
6. Cross-region/failover and disaster-recovery durability, backup restore reconciliation, deployment sequencing, and any no-downtime cutover.
7. Reconciliation, attempt/version inventory, orphan watch, late writes, lease renewal scheduling, and resolution authority remain separate designs under ADR-009.

## 12. Recommended implementation sequence

1. Approve scope, privacy, authorization, recovery, and write-control decisions; inventory historic data and identify any irrecoverable coverage gap.
2. Design and review a new migration, role grants, guarded routines, backfill, circular-FK handling, and coordinated deployment/rollback plan without editing V8.
3. Implement and test atomic reservation and key allocation, then fenced leases and selection, with exact owner-scoped handling. Prevent any legacy writer from bypassing the registries.
4. Exercise failure, rollback, concurrent duplicate, deletion, restore, and stale-worker cases. Use H2 for suitable fast tests and later separately authorized PostgreSQL validation for PostgreSQL guarantees.
5. Implement privacy-reviewed minimization and recovery/cleanup workflows only after their independent policies and evidence requirements are approved.
