# Storage operation and destination-key tombstone design

**Status:** Proposed for review, not approved or implemented. [ADR-009](adr/009-storage-operation-reliability.md) remains authoritative; this proposal does not resolve its privacy, retention, recovery, or deployment decisions.

## 1. Executive summary

Use two append-only PostgreSQL registries: one reserves each logical operation UUID, and one reserves each physical destination key. An operation's detailed row and its attempts refer to the registries, but the registries do not refer back to personal details. Controlled database write paths must insert each registry entry and its first detailed row in the same transaction. A committed registry entry is never deleted, changed, or reused, even after detailed records are removed.

Recommend one authoritative PostgreSQL database for **all participating NextRole environments and deployments**, with operation and attempt details co-located with the two registries. It reserves each exact destination key across all participating buckets, accounts, and regions, stronger than V8's bucket/key uniqueness. The registry need not retain the bucket, operation, attempt, generation, version, checksum, or owner forever. Its exact key still may be linkable and requires privacy review. This shared-authority topology and legacy compatibility require approval; it is not asserted to exist today.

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

These foreign keys ensure that live detailed rows have registry parents, but **do not by themselves prevent** recreating a deleted detail against an existing parent, or reassigning an attempt to a previously reserved key. The controlled write boundary below is essential.

### 3.1 Recommended write-path and role model

Recommend PostgreSQL `SECURITY DEFINER` functions with a protected schema and narrowly scoped execution rights. Functions participate in the caller's transaction; they do not commit independently. Names below describe proposed roles, not existing configuration:

| Role | Proposed authority |
|---|---|
| Schema owner | Non-login owner of tables, schemas and protective constraints; not assumable by runtime or routine roles. |
| Routine owner | Non-login, non-superuser owner of reviewed functions, with only the table rights needed by those functions; not a table owner, not `BYPASSRLS`, and not assumable by runtime roles. |
| Runtime service | Login role with schema usage and execution of specifically granted functions; no role membership or `SET ROLE` path to either owner, no direct insert, update, delete, truncate or DDL rights on these tables. Grant only the reads actually needed through restricted views or lookup routines. |
| Migration/maintenance | Separately authenticated, audited privileged role used only by an approved deployment or recovery procedure. It can assume schema ownership when required; it is never used by the running application. |

Revoke default `PUBLIC` execution on functions and any inherited table/schema privileges, including object creation in trusted schemas. Schema-qualify all referenced objects, set a safe function `search_path` with `pg_temp` last, avoid dynamic SQL based on caller input, and prevent untrusted creation or replacement of functions and operators in referenced schemas. Review privileges inherited through every role, including `PUBLIC`, and verify default privileges on future objects. Do not rely on row-level security alone, since a definer's privileges and RLS exemptions require separate review.

Use distinct functions for (1) operation reservation, (2) claim plus key/attempt allocation, (3) renewal and fenced state changes including exact-version selection, (4) owner-scoped reads, and (5) separately authorized retention/minimization. Each validates its allowed inputs and transitions; no generic write or arbitrary SQL function is exposed. Reserve inserts the operation registry entry using a plain `INSERT`, then the detail; allocation locks and validates the operation, inserts a new key registry entry, then creates the matching attempt and claim. A unique violation aborts that attempt; **never** use `ON CONFLICT DO NOTHING` followed by detail insertion. Immutable IDs and destination keys cannot be updated via a transition routine. A registry insert followed by a failure rolls back both rows. A pre-existing registry entry must never authorize detail creation, even if its old detail is gone.

The routine owner needs `INSERT` on registries but no `UPDATE`, `DELETE`, `TRUNCATE`, `ALTER`, or ownership of them. Registry foreign keys use `RESTRICT`, without cascades into registries. Defense-in-depth statement/row triggers rejecting update, delete, and truncate may be used, but privileges and controlled routines are primary; triggers are not protection from the schema owner or superuser. Controlled transition and retention functions must not provide a route to rewrite immutable identifiers, recreate deleted details, or remove registry rows.

Spring Boot services would call these functions through parameterized JDBC or JPA native queries within explicit, short Spring-managed transactions, using a separate transaction to resolve a uniqueness conflict after rollback. They must not call the current `saveAndFlush` methods for protected inserts or rely on ORM writes that runtime permissions prohibit. JWT-derived ownership is checked in the service and passed only as a trusted internal parameter; a shared database role and a caller-supplied UUID do not independently authenticate the end user. Owner-filtered results and trusted worker entry points need separately reviewed authorization, no direct public invocation, and no leakage of other owners' data.

Migration owners and database administrators can technically bypass SQL controls. Treat them as trusted, tightly controlled exceptions: pause writers for schema changes/backfills, require reviewed migration scripts and audited access, never remove or alter committed reservations, verify membership and grants afterward, and stop writes if integrity cannot be established. Break-glass recovery must reconcile authoritative registry history before reopening; it must not make an old ID or key reusable. No permission model protects against a malicious superuser, unreviewed backup restore, or loss of the authority's data.

An alternative is a protected `BEFORE INSERT` trigger on each detail table that inserts the corresponding registry row, together with privileges preventing direct registry mutation and identity-column updates. This can enforce fresh registration even for ORM inserts, but trigger behavior for backfill, bulk import, updates, exceptions, and administrative disablement is less explicit and requires the same privilege separation. Recommend routines for a clear, auditable API and transaction boundary; neither approach is approved or validated yet.

### 3.2 Uniqueness boundary and deployment consequences

| Candidate scope | What a local primary key proves | Consequence |
|---|---|---|
| One database/deployment | Uniqueness only among its own writers and retained history. | Independent deployments can reuse an ID or key; not sufficient for ADR-009's global operation-ID requirement. |
| All buckets in one deployment | One registry rejects the same exact key even in another bucket. | Covers bucket/account/region changes only when all writers consult that registry; other databases remain outside it. |
| All NextRole environments and deployments | A single shared transactional authority can enforce the same ID and exact key across all participating writers. | Recommended to meet the global requirement, subject to availability, isolation, operational, and product approval. |

For the recommendation, all participating writers use one authoritative PostgreSQL database and the same registry tables; operation and attempt detail tables reside there too, so both registry/detail inserts and foreign keys remain local and atomic. Environment or tenant segregation of detail access is mandatory, but a namespace partition must not partition registry uniqueness. A separate local database per environment with asynchronous replication, independent registries, or merely random UUIDs does **not** prove global uniqueness. If the authority is unavailable or partitioned, fail closed for new allocations and publication; do not fall back to a local registry. This topology has shared-failure, latency, blast-radius, access-isolation, and data-residency trade-offs requiring approval. If any environment or external writer is excluded, the claim is explicitly limited to participating writers and cannot be called a NextRole-wide guarantee; an alternative global coordinator and its atomicity would need a separate design.

New keys should include a centrally allocated, immutable, non-personal environment/deployment namespace and opaque attempt component under an approved storage prefix; namespace assignment itself needs durable, non-reused governance. Prefixes improve operational separation but are not the uniqueness authority. The exact full key is checked across all buckets and namespaces. Moving or copying a selected object to a different bucket using the same key would be a new physical write and is not permitted by this non-reuse rule: reserve a fresh key, record a new attempt and exact version, and design any publication change separately. AWS account or region changes do not reset the registry. Existing legacy keys need not match the new format, but must be inventoried and reserved exactly as used; incompatible or duplicate historic keys require explicit review, not rewriting history. Untracked AWS writers remain outside the guarantee until controlled.

## 4. Operation-ID lifecycle

1. Authenticate the caller; derive ownership from the current authenticated identity, never from a trusted public `owner_id`. In one transaction insert the new UUID into `storage_operation_ids` and create `storage_operations` with its owner and immutable intent. A uniqueness conflict never creates a second detailed row.
2. On conflict, use a separate owner-scoped lookup of the detailed row. Same owner and the same authoritative intent fields **and** server-generated fingerprint may receive the existing pending or completed result. Same owner with different intent is a conflict. The fingerprint alone is neither authorization nor proof of equality.
3. If no owner-scoped detailed row exists, return the same not-found behavior whether the operation is absent, belongs to another owner, or has only a tombstone. Do not query or expose another owner's intent or report why no detail was returned. If details were deleted, the system cannot establish owner or intent and must not recreate them or promise an idempotent result; a new operation requires a new ID and a fresh authorized request.
4. Once details are eligible for removal under a separately approved policy, remove or pseudonymize personal information in details while keeping the UUID-only registry row. No owner FK is needed in the permanent registry. A UUID or pseudonym can remain linkable; neither is presumed anonymous.

Recommended external semantics, subject to API approval:

| Request | Proposed behavior |
|---|---|
| New operation | Server generates an unpredictable UUID, atomically reserves it with authenticated owner and intent, and returns it only after commit. A generated collision is handled internally with a fresh ID. |
| Retry by ID, same owner and same intent, details present | Return the authorized existing pending/terminal state or completed result; do not start a parallel attempt. |
| Retry by ID, same owner and different intent, details present | Return an intent conflict without changing the existing operation. |
| Different owner | Return the same not-found response as an unknown ID; do not disclose state or intent. |
| Existing tombstone without details | Return the same not-found response as an unknown ID; never recreate details or claim to recognize the owner. |
| Unknown ID or deleted details on lookup/retry | Return not-found; do not implicitly turn a lookup/retry into a new reservation. |

Recommend server-generated IDs; clients may present a previously issued ID for an authorized retry, not choose the initial operation ID. A lost create response may mean a reservation committed but its ID never reached the caller. Recovery needs a separately reviewed, owner-scoped creation idempotency token or lookup protocol, its own retention policy, and conflict/abuse controls; it cannot be solved by silently creating another operation. The token must not become an indefinite personal-data tombstone by default.

If a future API allows caller-supplied creation IDs, a successful first reservation necessarily differs from a rejection for an already-reserved ID, so a create endpoint cannot hide the distinction between *unused* and *reserved* IDs while also accepting unused IDs. Uniform not-found handling above applies to lookup/conflict resolution, not to that inherent create-time oracle; response timing can also leak information. Rate limits and authorization mitigate but do not eliminate this trade-off. Do not present uniform error wording as a complete existence-oracle defense.

## 5. Destination-key lifecycle

When a worker legitimately claims an operation, allocate a new attempt UUID and opaque destination key. Under the operation row lock and live fencing claim, insert the key registry entry and the corresponding attempt, including its operation, generation, destination bucket, and key, in one transaction. Commit before any S3 request. A key collision fails allocation; choose a fresh candidate in a new valid claim transaction. Do not perform remote I/O on an uncommitted allocation or after an unknown commit result without resolving it.

Each later physical attempt gets a new registry entry and different key, including after a known failure. A failed, ambiguous, completed, expired, or deleted attempt never releases its key. A timeout or expired lease does not prove a remote request stopped; ambiguous attempts remain recorded and under reconciliation or orphan watch as appropriate. Never select the latest version merely because it is latest, and never retry an ambiguous physical write using its original key.

Registry rows intentionally do not associate a key with its operation or generation after detail deletion. That association and exact bucket/version evidence remain in detailed records while needed for recovery, authorization, selection, and retention. Deleting a detailed attempt must never permit a new attempt with its reserved key: the controlled insertion routine must require a successful **new** registry insert, not just an existing FK target.

## 6. Transactions, concurrency, and recovery

- **Atomic reservation:** registry insertion and first detail insertion commit or roll back together. The unique primary key serializes concurrent duplicate IDs. On conflict, end or roll back the failed transaction before owner-scoped resolution; never catch a PostgreSQL constraint violation and continue in an aborted transaction. Handle serialization failures/deadlocks explicitly.
- **Atomic claim and allocation:** acquire the operation row lock, check allowed state and deadline using database time, advance generation, generate a fresh lease token, and insert a fresh key reservation and matching-generation attempt in the same transaction. Concurrent workers cannot both acquire the same live claim. Do not hold locks over external I/O.
- **Fenced work:** renewal and transitions check operation ID, state, token, generation, and unexpired database-time lease. Evaluate expiry against fresh database wall-clock time after acquiring any contended row lock and again in the conditional mutation; PostgreSQL `CURRENT_TIMESTAMP` is fixed at transaction start and can be stale after a lock wait. A two-minute initial lease is renewable under ADR-009; no renewal interval is selected here. A later generation fences logical publication, not an already-sent request. Completion selects one persisted same-operation, current-generation attempt with an exact valid version through a fenced transaction; the existing selected-attempt constraint and partial unique index are complementary safeguards. Define the publication linearization point and handle lock waits and commits that cross lease expiry in the implementation review; do not claim a transaction-start timestamp proves a live lease.
- **Rollback versus uncertain commit:** a transaction that definitively rolls back leaves neither registry entry nor detail; no external write may have begun, so the candidate is not a used destination. A lost acknowledgement makes commit outcome unknown: query durable state and resolve the claim before proceeding. A process crash after commit leaves both reservation and attempt for recovery, not an available key.
- **Availability and durability:** database unavailability prevents new reservations, claims, new external writes, and publication decisions. Previously started requests may still complete. Lease expiry, operation expiry, failure, and deletion of details never release registry entries. Protect backups, replicas, point-in-time recovery, failover, and disaster-recovery procedures against loss or divergence of committed registry entries; restore to an earlier point without reconciling all subsequently reserved IDs and keys invalidates the guarantee. During uncertain recovery freeze writes until authoritative history is restored and reconciled; a new key namespace alone cannot restore operation-ID history. Any degraded recovery protocol requires separate approval and an explicit coverage limitation.

Primary keys, foreign keys, transaction atomicity, and privileges provide database-enforced pieces. Canonical intent comparison, authorized owner handling, legitimate claims, the order before external I/O, safe deletion eligibility, and response behavior require enforced routines and application protocols. Neither a UUID collision probability nor a lease timeout is the guarantee.

## 7. Relationship to state and retention

`RESERVED`, `IN_PROGRESS`, `FAILED_RETRYABLE`, `RECONCILIATION_REQUIRED`, `COMPLETED`, `FAILED_FINAL`, and `EXPIRED` details all retain their operation registry entry. Each attempt's key is independently retained regardless of attempt state. A selected attempt remains associated with the completed operation and exact version as long as needed for authorized use and lifecycle management; no tombstone authorizes serving or parsing an object.

Do not delete or minimize records needed for unresolved remote effects, potentially late writes, orphan watch, incident investigation, or an eligible selected result. Cleanup is allowed only when durable ledger state proves an object is not selected and cannot become selected; ambiguity requires preserving evidence and manual resolution. Once all relevant legal, privacy, authorization, object lifecycle, and recovery obligations permit removal, delete or minimize detailed data under a reviewed transaction, retaining both registries. A permanent tombstone alone does not provide evidence for recovery.

V8's two `ON DELETE RESTRICT` foreign keys block deleting a completed operation and its selected attempt even within one ordinary transaction. A later migration could replace the circular constraints with carefully reviewed `DEFERRABLE INITIALLY DEFERRED` `NO ACTION` foreign keys, preserving same-operation and selected-state checks, so a controlled transaction can delete eligible attempts and operation together, with constraints checked at commit. Validate generated-column compatibility, all concurrent readers/writers, and PostgreSQL behavior before choosing this option. Alternatively design another explicitly reviewed deletion mechanism. Do not temporarily falsify completion state, silently disable constraints, or cascade-delete recovery evidence.

Tombstones exclude direct owner identity and intent, which supports ADR-009's data-minimization goal but does not establish anonymity or legal compliance. Exact keys, especially historical keys containing client information or stable identifiers, can remain personal or linkable. Inventory them before permanent retention. Account-deletion handling, legal basis, applicable retention periods, backups, logs, access control, and any pseudonymization remain privacy/legal decisions; no retention period is proposed. If an exact historic key is unacceptable to retain, review a collision-safe alternative and its operational/key-management implications before accepting the design.

While needed, detailed evidence includes owner and authorization context, immutable intent and source identity, attempt-to-operation association, destination bucket/key and generation, lease and state, selected exact version, observed checksum/size, and reconciliation or incident evidence. Limit access and retain only what the applicable purpose requires. For account deletion, the V8 owner FK prevents simply deleting the identity; determine whether evidence may be deleted, or whether a separately approved pseudonymization/detachment scheme can preserve required recovery without exposing an owner. Unresolved incidents may need evidence preserved until a lawful, reviewed resolution; a registry-only row is not a substitute.

Review backup and log copies separately: deletion or pseudonymization from live details does not erase historical backups, replicas, audit trails, or application logs. Define access, redaction, expiry and restoration procedures under legal review, ensuring a restore does not resurrect deleted personal detail or discard permanent tombstones. Questions for privacy/legal approval include the basis for retaining UUIDs and exact keys indefinitely, identifiability of historic keys, treatment of unresolvable incidents and deletion requests, permissible pseudonyms and links, backup handling, and lawful retention of operational records. No legal outcome or period is assumed.

## 8. Migration from V8

1. Inventory all current V8 operation rows and attempt rows; every known S3 bucket's existing objects, **all accessible object versions and delete markers**; other known databases, environments, deployments and writers; and available backups, audit logs, exports and other records. Recover previously deleted operation IDs and destination keys where reliable evidence exists. Document source, time range, access limitations, version-listing completeness, ownership, reconciliation and de-duplication evidence; listing present versions alone does not reveal deleted historical versions or every operation ID. S3 inventory must be separately authorized; this proposal performs no AWS inspection.
2. Quiesce storage allocation and all old writers, including background jobs and other application instances, for a conservative cutover. Confirm no writes continue while inventory, backfill, validation, constraints, permissions, and new writer activation occur. This coordinated write outage is recommended; the entire application need not necessarily be unavailable. A no-downtime expand/contract rollout requires separately reviewed dual-write compatibility, barriers, and proof that old writers cannot bypass the registry.
3. Create empty registries in a new migration; never edit V8. Check for duplicate operation IDs across all data sources and duplicate **key text across buckets** as well as bucket/key pairs. V8's current constraints cover only live operations and live bucket/key pairs. Detect incompatible encodings, empty or oversized keys, unsafe index widths, and sensitive historical key material. Do not silently deduplicate conflicting histories or transform keys; stop for explicit resolution. Confirm whether same key in multiple buckets is a genuine historic reuse and how to remediate without asserting an impossible past guarantee.
4. Backfill all provably known operation IDs and keys, including valid historical records not present in the two V8 tables, then verify counts, membership, exact comparisons, and referential integrity. Add registry foreign keys and enforce append-only permissions and controlled insert paths. Plan and validate replacement of V8's circular deletion constraints separately, as described above. Keep selected-attempt integrity intact.
5. Deploy registry-aware writers, disable all bypassing paths, verify permissions and transactional behavior, and resume writes only after the cutover barrier. Rollback of application binaries must not restore old writers that can bypass the registry. A rollback must preserve every registry entry already committed and must never drop or truncate registries; if that cannot be guaranteed, stop writes and roll forward or use a reviewed recovery procedure. Registry data survives application rollback.

The migration may need locks and table scans, depending on size, indexes, PostgreSQL version, and constraint-validation method. Estimate and rehearse timing separately. An online implementation is possible in principle but is not assumed safe or required by this proposal.

**Coverage gate:** V8 alone cannot reconstruct missing deleted records or external writes. Guarantee non-reuse only for the verified, backfilled history plus compliant allocations after the protected cutover, within the participating writer boundary. Record unknown periods and sources as gaps; freeze affected allocation or adopt a separately approved quarantined namespace/protocol until risk is resolved. A fresh key namespace cannot recover missing operation IDs or prove historic global non-reuse. Product and privacy owners must explicitly accept any residual historical limitation before enabling the affected workflow; do not relabel an unverified interval as covered.

## 9. Database compatibility and validation

PostgreSQL primary keys, foreign keys, transactions, locks, constraints, permissions, and controlled routines are proposed to enforce the stated database-side pieces; none of this proposal has been PostgreSQL-validated. Verify `COLLATE "C"` with the chosen database encoding and exact stored S3 UTF-8 bytes, including case, composed versus decomposed characters and trailing spaces; never normalize legacy identities. A text B-tree index must accommodate the maximum encoded key plus index overhead for the actual PostgreSQL block size; do not assume the S3 limit alone guarantees indexability. Confirm that V8's `varchar(1024)` foreign-key column and the registry's `text` column have compatible equality operators and deterministic collations, or explicitly migrate both consistently after review.

Test concurrent duplicate inserts and blocking, uniqueness conflicts, transaction rollback and isolation, routine privileges, lock waits and fresh database time. For V8's circular FKs, compare deferrable `NO ACTION` with a separately designed deletion mechanism; `RESTRICT` is not a drop-in deferrable choice. Verify the generated selected-state column and all relevant FK actions on the chosen PostgreSQL version before selecting either mechanism. Rehearse committed-registry durability across failover, backup restore and point-in-time recovery; independent databases or asynchronous replication cannot be treated as a synchronous global authority.

H2 can exercise compatible service behavior, basic uniqueness, owner isolation, retries, and rollback scenarios using an appropriate test schema. It does not prove PostgreSQL migration execution, collations, generated-column foreign keys, row-locking, concurrent insertion behavior, deferred constraints, or privileges. PostgreSQL validation is deferred; no PostgreSQL test infrastructure is proposed or requested here.

## 10. Alternatives and trade-offs

- **Keep all V8 rows forever:** simple live-row uniqueness, but retains owner links and detailed personal data, conflicts with minimization goals, and can obstruct account deletion.
- **Reserve only `(bucket, key)`:** matches S3 object location and V8 but permits the same key in another bucket. The proposed global key rule is stronger; its impact on legacy data and bucket migrations requires approval.
- **Permanent registry containing owner, intent, attempt, and generation:** can retain more retry/recovery context, but creates long-lived links not needed for uniqueness. Keep such data in separately governed detailed records instead.
- **Hash keys instead of storing exact text:** reduces exposure only under additional assumptions and still permits linkability. Digest collision handling must be conservative and cannot simply treat a digest as an exact identity; key rotation and historical lookup introduce further risks. Exact registry keys provide straightforward equality but require privacy review.
- **Random IDs/keys without a registry:** extremely low collision probability is not permanent non-reuse, especially after deletion, restore, or alternate writers.
- **FKs without protected insert routines:** ensure a tombstone exists but allow a deleted detail to be recreated against it. They do not satisfy the non-reuse requirement.

## 11. Open decisions requiring approval

1. Approve or reject the recommended shared database across environments, its isolation/residency/availability costs, global exact-key scope, namespace governance, bucket migration behavior, and treatment of historical conflicts or missing history.
2. Privacy/legal basis for permanent exact keys and UUIDs, linkability, sensitive legacy keys, account deletion, backup retention, and periods for detailed records. Decide whether minimization without deletion is ever necessary for unresolved evidence.
3. Approve the recommended controlled database routines or a demonstrably equivalent mechanism; role ownership, administrative break-glass procedures, auditing, and protections against bypass.
4. Safe deletion of cyclic V8 details, deferred-constraint feasibility, eligibility criteria, and preservation of selected results and unresolved incidents.
5. Approve server-generated operation IDs, lost-create-response recovery and any separate idempotency token, creation/retry API and existence-oracle trade-offs, authoritative immutable intent fields, and behavior once owner-scoped details are gone.
6. Cross-region/failover and disaster-recovery durability, backup restore reconciliation, deployment sequencing, and any no-downtime cutover.
7. Reconciliation, attempt/version inventory, orphan watch, late writes, lease renewal scheduling, and resolution authority remain separate designs under ADR-009.

## 12. Recommended implementation sequence

1. Approve scope, privacy, authorization, recovery, and write-control decisions; inventory historic data and identify any irrecoverable coverage gap.
2. Design and review a new migration, role grants, guarded routines, backfill, circular-FK handling, and coordinated deployment/rollback plan without editing V8.
3. Implement and test atomic reservation and key allocation, then fenced leases and selection, with exact owner-scoped handling. Prevent any legacy writer from bypassing the registries.
4. Exercise failure, rollback, concurrent duplicate, deletion, restore, and stale-worker cases. Use H2 for suitable fast tests and later separately authorized PostgreSQL validation for PostgreSQL guarantees.
5. Implement privacy-reviewed minimization and recovery/cleanup workflows only after their independent policies and evidence requirements are approved.
