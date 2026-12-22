# Storage operation and destination-key tombstone design

**Status:** The per-environment authority, staging model, lost-response mapping and publication rules below are settled by the amendment to [ADR-009](adr/009-storage-operation-reliability.md). The detailed schema, write controls, privacy and operational mechanisms remain unimplemented and require review.

**C2A-R3 review:** The [architecture decision review](#c2a-r3--architecture-decision-review) records the adopted decisions and supersedes its earlier cross-environment shared-authority recommendation.

## 1. Executive summary

Use two append-only PostgreSQL registries: one reserves each logical operation UUID, and one reserves each physical destination key. An operation's detailed row and its attempts refer to the registries, but the registries do not refer back to personal details. Controlled database write paths must insert each registry entry and its first detailed row in the same transaction. A committed registry entry is never deleted, changed, or reused, even after detailed records are removed.

Use a separate PostgreSQL authority per environment; never share one authority across development, staging and production. All participating deployments in one environment use its authority, with operation and attempt details co-located with the registries. The proposed exact-key registry rejects reuse across that environment's participating buckets, accounts and regions, stronger than V8's bucket/key uniqueness; global uniqueness across environments is not guaranteed. The registry need not retain the bucket, operation, attempt, generation, version, checksum, or owner forever. Its exact key still may be linkable and requires privacy review. The schema and legacy compatibility are not yet approved or implemented.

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
| One database/deployment | Uniqueness only among its own writers and retained history. | Insufficient if other deployments in the same environment use independent authorities. |
| All deployments and buckets in one environment | One environment authority can reject the same ID or exact key across its participating writers and buckets. | **Selected scope**; account and region changes remain covered only while all writers use this authority. |
| All NextRole environments | A shared authority or equivalent global coordinator would be required. | Not selected; cross-environment uniqueness is not guaranteed. |

Within each environment, all participating deployments use its authoritative PostgreSQL database and the same registry tables; operation and attempt details are co-located, so registry/detail inserts and foreign keys remain local and atomic. Separate environments use separate authorities, credentials and access boundaries. Independent databases, asynchronous replication and random UUIDs do **not** prove cross-environment uniqueness. If an environment's authority is unavailable or partitioned, fail closed for new allocations and publication; do not fall back to another registry. Within an environment, writers that bypass the authority remain outside the guarantee.

New keys should include a non-personal environment/deployment namespace and opaque attempt component under an approved storage prefix; namespace governance requires review. Prefixes improve operational separation but are not a cross-environment uniqueness authority. Within an environment, the proposed exact full key is checked across all participating buckets and namespaces. Moving or copying a selected object to a different bucket using the same key would be a new physical write and is not permitted by this proposed rule: reserve a fresh key, record a new attempt and exact version, and design any publication change separately. AWS account or region changes do not reset the environment registry. Existing legacy keys need not match the new format, but must be inventoried and reserved exactly as used; incompatible or duplicate historic keys require explicit review, not rewriting history. Untracked AWS writers remain outside the guarantee until controlled. Distinct environments must isolate their physical storage and writers; prefixes alone do not prove global non-reuse if environments share a bucket.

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

Use server-generated IDs; clients may present a previously issued ID for an authorized retry, not choose the initial operation ID. A lost create response may mean a reservation committed but its ID never reached the caller. Use the temporary owner-scoped creation idempotency mapping in the [decision review](#2--lost-operation-creation-response), independently retained from the permanent tombstone. Its window and conflict/abuse controls require review; do not silently create another operation on recovery.

If a future API allows caller-supplied creation IDs, a successful first reservation necessarily differs from a rejection for an already-reserved ID, so a create endpoint cannot hide the distinction between *unused* and *reserved* IDs while also accepting unused IDs. Uniform not-found handling above applies to lookup/conflict resolution, not to that inherent create-time oracle; response timing can also leak information. Rate limits and authorization mitigate but do not eliminate this trade-off. Do not present uniform error wording as a complete existence-oracle defense.

## 5. Destination-key lifecycle

When a worker legitimately claims an operation, allocate a new attempt UUID and opaque destination key. Under the operation row lock and live fencing claim, insert the key registry entry and the corresponding attempt, including its operation, generation, destination bucket, and key, in one transaction. Commit before any S3 request. A key collision fails allocation; choose a fresh candidate in a new valid claim transaction. Do not perform remote I/O on an uncommitted allocation or after an unknown commit result without resolving it.

Each later physical attempt gets a new registry entry and different key, including after a known failure. A failed, ambiguous, completed, expired, or deleted attempt never releases its key. A timeout or expired lease does not prove a remote request stopped; ambiguous attempts remain recorded and under reconciliation or orphan watch as appropriate. Never select the latest version merely because it is latest, and never retry an ambiguous physical write using its original key.

Registry rows intentionally do not associate a key with its operation or generation after detail deletion. That association and exact bucket/version evidence remain in detailed records while needed for recovery, authorization, selection, and retention. Deleting a detailed attempt must never permit a new attempt with its reserved key: the controlled insertion routine must require a successful **new** registry insert, not just an existing FK target.

## 6. Transactions, concurrency, and recovery

- **Atomic reservation:** registry insertion and first detail insertion commit or roll back together. The unique primary key serializes concurrent duplicate IDs. On conflict, end or roll back the failed transaction before owner-scoped resolution; never catch a PostgreSQL constraint violation and continue in an aborted transaction. Handle serialization failures/deadlocks explicitly.
- **Atomic claim and allocation:** acquire the operation row lock, check allowed state and deadline using database time, advance generation, generate a fresh lease token, and insert a fresh key reservation and matching-generation attempt in the same transaction. Concurrent workers cannot both acquire the same live claim. Do not hold locks over external I/O.
- **Fenced work:** renewal and transitions check operation ID, state, token, generation, and unexpired database-time lease. Evaluate expiry against fresh database wall-clock time after acquiring any contended row lock and again in the conditional mutation; PostgreSQL `CURRENT_TIMESTAMP` is fixed at transaction start and can be stale after a lock wait. A two-minute initial lease is renewable under ADR-009; no renewal interval is selected here. A later generation fences logical publication, not an already-sent request. Completion selects one persisted same-operation, current-generation attempt with an exact valid version through a fenced transaction; the existing selected-attempt constraint and partial unique index are complementary safeguards. The adopted authorization and commit semantics, including a commit after expiry, are specified in the [C2A-R3 review](#3--lease-expiry-and-publication-linearization).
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

**Coverage gate:** V8 alone cannot reconstruct missing deleted records or external writes. Guarantee non-reuse only for the verified, backfilled history plus compliant allocations after the protected cutover, within each environment's participating writer boundary. Record unknown periods and sources as gaps; freeze affected allocation or adopt a separately approved quarantined namespace/protocol until risk is resolved. A fresh key namespace cannot recover missing operation IDs or prove historic non-reuse. Product and privacy owners must explicitly accept any residual historical limitation before enabling the affected workflow; do not relabel an unverified interval as covered.

## 9. Database compatibility and validation

PostgreSQL primary keys, foreign keys, transactions, locks, constraints, permissions, and controlled routines are proposed to enforce the stated database-side pieces; none of this proposal has been PostgreSQL-validated. Verify `COLLATE "C"` with the chosen database encoding and exact stored S3 UTF-8 bytes, including case, composed versus decomposed characters and trailing spaces; never normalize legacy identities. A text B-tree index must accommodate the maximum encoded key plus index overhead for the actual PostgreSQL block size; do not assume the S3 limit alone guarantees indexability. Confirm that V8's `varchar(1024)` foreign-key column and the registry's `text` column have compatible equality operators and deterministic collations, or explicitly migrate both consistently after review.

Test concurrent duplicate inserts and blocking, uniqueness conflicts, transaction rollback and isolation, routine privileges, lock waits and fresh database time. For V8's circular FKs, compare deferrable `NO ACTION` with a separately designed deletion mechanism; `RESTRICT` is not a drop-in deferrable choice. Verify the generated selected-state column and all relevant FK actions on the chosen PostgreSQL version before selecting either mechanism. Rehearse committed-registry durability across failover, backup restore and point-in-time recovery; divergent databases or asynchronous replicas cannot independently act as the same environment's authority.

H2 can exercise compatible service behavior, basic uniqueness, owner isolation, retries, and rollback scenarios using an appropriate test schema. It does not prove PostgreSQL migration execution, collations, generated-column foreign keys, row-locking, concurrent insertion behavior, deferred constraints, or privileges. PostgreSQL validation is deferred; no PostgreSQL test infrastructure is proposed or requested here.

## 10. Alternatives and trade-offs

- **Keep all V8 rows forever:** simple live-row uniqueness, but retains owner links and detailed personal data, conflicts with minimization goals, and can obstruct account deletion.
- **Reserve only `(bucket, key)`:** matches S3 object location and V8 but permits the same key in another bucket. The proposed environment-wide exact-key rule is stronger; its impact on legacy data and bucket migrations requires approval.
- **Permanent registry containing owner, intent, attempt, and generation:** can retain more retry/recovery context, but creates long-lived links not needed for uniqueness. Keep such data in separately governed detailed records instead.
- **Hash keys instead of storing exact text:** reduces exposure only under additional assumptions and still permits linkability. Digest collision handling must be conservative and cannot simply treat a digest as an exact identity; key rotation and historical lookup introduce further risks. Exact registry keys provide straightforward equality but require privacy review.
- **Random IDs/keys without a registry:** extremely low collision probability is not permanent non-reuse, especially after deletion, restore, or alternate writers.
- **FKs without protected insert routines:** ensure a tombstone exists but allow a deleted detail to be recreated against it. They do not satisfy the non-reuse requirement.

## 11. Open decisions requiring approval

1. Approve the proposed environment-wide exact-key scope and its legacy/bucket-migration consequences, namespace governance, and treatment of historical conflicts or missing history. Per-environment operation-ID authority is settled.
2. Privacy/legal basis for permanent exact keys and UUIDs, linkability, sensitive legacy keys, account deletion, backup retention, and periods for detailed records. Decide whether minimization without deletion is ever necessary for unresolved evidence.
3. Approve the recommended controlled database routines or a demonstrably equivalent mechanism; role ownership, administrative break-glass procedures, auditing, and protections against bypass.
4. Safe deletion of cyclic V8 details, deferred-constraint feasibility, eligibility criteria, and preservation of selected results and unresolved incidents.
5. Approve the retry mapping's retention, exact creation/recovery API and abuse controls, authoritative immutable intent fields, and behavior once owner-scoped details are gone. The owner-scoped mapping and server-generated IDs are settled.
6. Cross-region/failover and disaster-recovery durability, backup restore reconciliation, deployment sequencing, and any no-downtime cutover.
7. Approve implementation details for reconciliation, attempt/version inventory, orphan watch, late writes, lease renewal scheduling, physical writer exclusion, and resolution authority. The publication authorization point and commit-after-expiry rule are settled.

## 12. Recommended implementation sequence

1. Approve scope, privacy, authorization, recovery, and write-control decisions; inventory historic data and identify any irrecoverable coverage gap.
2. Design and review a new migration, role grants, guarded routines, backfill, circular-FK handling, and coordinated deployment/rollback plan without editing V8.
3. Implement and test atomic reservation and key allocation, then fenced leases and selection, with exact owner-scoped handling. Prevent any legacy writer from bypassing the registries.
4. Exercise failure, rollback, concurrent duplicate, deletion, restore, and stale-worker cases. Use H2 for suitable fast tests and later separately authorized PostgreSQL validation for PostgreSQL guarantees.
5. Implement privacy-reviewed minimization and recovery/cleanup workflows only after their independent policies and evidence requirements are approved.

## C2A-R3 — Architecture Decision Review

**Status:** The decisions below are adopted in amended ADR-009. Detailed security, privacy, infrastructure and implementation approvals remain open; no database validation or implementation is implied.

### 1 — Global uniqueness authority

**Problem and failure scenario.** A database-local primary key cannot stop a different deployment from committing the same operation ID or exact destination key. An environment may be offline, restored to an older backup, or operate in a different AWS account or region. Random identifiers and environment prefixes reduce accidental collisions but do not by themselves prove permanent non-reuse.

| Alternative | Uniqueness and atomicity | Isolation, availability, disaster recovery and privacy |
|---|---|---|
| **One shared PostgreSQL authority and detailed ledger** | One strongly consistent database could enforce cross-environment operation-ID and exact-key uniqueness with atomic local detail insertion. | Not selected: development, staging and production would share failure, administrative and data boundaries. |
| **Dedicated central registry service/database; environment-specific ledgers** | A strongly consistent central registry can reserve global IDs and keys, but its commit and local detail creation are **not one atomic transaction**. A committed central reservation may outlive a failed or uncertain local transaction. Safe recovery requires durable, idempotent allocation coordination, permanently burning reservations when outcome is unresolved, and local protection against recreating deleted detail; a central uniqueness check alone is insufficient. | Environment data and credentials can remain separated, while each environment needs a distinct least-privilege service identity and authenticated, authorized access to the central service. Central outages block new allocations; local-ledger outages block that environment's publication. Coordinated backups, recovery and split-brain prevention are needed across central and local systems. The central registry can hold minimal identifiers, but exact keys and coordination metadata may remain linkable and cross residency boundaries. |
| **Globally coordinated ID/key allocation** | A linearizable allocator or permanently assigned disjoint namespaces can prevent duplicate issuance only if allocation state, namespace ownership, epoch recovery, and writer compliance are durable and globally coordinated. Local creation is not automatically atomic with allocation. A random UUID, clock-based ID, or independently configured prefix is probabilistic or operational separation, not a permanent uniqueness constraint. Existing exact keys and arbitrary legacy IDs also need a registry or equivalent history. | Separate environment credentials and storage are possible, but the coordinator and namespace governance are shared security and availability boundaries. Rollback, reused namespaces, stale writers, or independent restored replicas can violate uniqueness. Fail closed when allocation authority or its proven state is unavailable; residency and privacy depend on the allocator's stored metadata. |

**Settled decision.** Use a separate PostgreSQL authority in each environment, co-locating that environment's permanent registries and detailed ledger. All deployments participating in one environment must use its single authoritative state. Do not share the authority across development, staging and production. No application may fall back to an independent allocator when its environment authority is unreachable.

The proposed key boundary is the full exact destination key across the environment's participating buckets, AWS accounts and regions; bucket is not part of uniqueness. Operation IDs and keys are **not guaranteed unique across environments**. An environment prefix is not a substitute for an authority. A bucket/region/account migration that creates a new physical object uses a newly reserved key and its own attempt; no same-key exception is assumed. The database enforces this only for participating writers with complete authority history. Administrative writes, excluded deployments and legacy keys outside the inventory are not covered. The historical-coverage gate in section 8 remains mandatory.

**Guarantees provided, if implemented as specified.** A committed registry entry and first detail row are atomic in the environment database, and its uniqueness constraints and controlled writes can prevent reuse across covered participants in that environment, including after detail removal. Failover and recovery must preserve every acknowledged reservation and exclude divergent primaries. A committed ID or key reservation never expires with a lease.

**Guarantees not provided.** No database constraint prevents privileged bypass, unrelated S3 writers, data loss, restoration to stale history, or historical reuse that cannot be reconstructed. This does not make PostgreSQL and S3 atomic or prevent physical orphans. Per-environment copies or asynchronous replication are not an equivalent global authority.

**Operational and privacy consequences.** Use separately authenticated, least-privilege environment roles and network controls; verify that no development principal can inspect or mutate production records or credentials. Availability is deliberately sacrificed on partition or uncertain restore rather than silently permitting allocation or publication. Preserve each environment's registry history through backup, restoration and failover; reconcile uncertain history before reopening writes. Review data residence and cross-environment access, including key linkability and exact legacy keys.

**Approval required.** Infrastructure and security must approve the concrete isolation, data location, availability and disaster-recovery arrangements. Product and privacy owners must approve historical coverage and the consequences of the proposed environment-wide exact-key scope.

### 2 — Lost operation-creation response

**Problem and failure scenario.** A client sends creation, the server commits the operation and its permanent ID reservation, but the response containing the server-generated operation ID is lost. A blind retry as a new creation can produce a second operation. Neither an operation-ID tombstone nor a token supplied only in the lost response can identify the first request to the client.

**Alternatives considered.** Server-generated operation ID alone cannot recover a lost first response. Client-selected operation IDs permit direct retry but introduce a creation-time existence oracle and let callers choose identifiers. Searching by owner and intent may return multiple legitimate operations and expose unnecessary history. A temporary owner-scoped client-generated idempotency key supports deterministic recovery without making the permanent operation tombstone retain owner or intent indefinitely.

**Settled decision.** Require the client to generate a high-entropy unpredictable key, save it before sending, and reuse it for the same creation attempt. Scope it to the authenticated owner, environment and creation endpoint or operation class; never trust an owner identifier supplied in a request body. Limit key format and length and do not place it in URLs or logs. Store a keyed digest rather than the raw key in a temporary retry record, with versioned key-management and rotation procedures that preserve lookup for the whole approved retry window. A digest is still potentially linkable and is not an authorization credential. Authentication and current owner authorization are required on every recovery.

Within one database transaction, claim the owner-scoped retry key, create the server-generated operation ID and permanent tombstone, and persist the detailed immutable intent and temporary mapping to the operation. Serialize concurrent uses of the same scoped key. A retry while the mapping and authorized detail exist returns the same operation ID and existing pending or completed result only after comparing the authoritative immutable intent fields as well as any server-generated fingerprint. Different intent returns a conflict to the same authenticated owner; another owner cannot retrieve the mapping or operation. A request using the same raw key under a different owner is independently scoped and conveys no access to the original owner's operation. Do not treat possession of the key, a fingerprint, or a digest as proof of ownership.

The create and recovery contract must distinguish **new creation** from **retry/recovery**. Recovery with an unknown, expired, deleted, or inaccessible retry record returns the same non-disclosing unavailable/not-found outcome and never creates an operation. On expiration or deletion, the server may no longer recognize that key: it cannot infer whether a later apparent creation is a retry of the old request. Require an explicit new-create action with a fresh key; the client must be told that it may create a second logical operation and must not silently submit the old request as new. If the client loses its key, safe automatic recovery is not guaranteed. Define the exact API surface and user-facing behavior separately.

Keep the temporary retry mapping only for a product- and privacy-approved window, not a fabricated period. During that window, either retain the minimum authorized operation detail needed to compare intent and return the ID, or return the same non-disclosing unavailable outcome if policy requires earlier removal; do not resurrect deleted details. Expire/delete the mapping and its owner link under an approved policy, independently of the permanent, minimal operation-ID tombstone.

**Guarantees provided, if implemented as specified.** A committed creation and retry mapping are atomic in the co-located design; a same-owner, same-intent retry during the supported window can recover the same ID even when the response was lost. Concurrent duplicates converge on one operation. Different intent is rejected without changing the existing operation.

**Guarantees not provided.** Recovery is not guaranteed after mapping expiry, account deletion, loss of the client key, irrecoverable restore, or early deletion of required detail. A digest is not anonymity, and this temporary mapping does not permanently reserve the client key. An expired key cannot be recognized forever without additional retention. The permanent operation ID remains reserved regardless of retry-record deletion.

**Operational and privacy consequences.** Rate-limit creation and recovery, restrict mapping reads, protect keyed-digest secrets and their rotation, avoid logging tokens, and include retry mappings in account-deletion, backup, restore and access policies. Document that same-owner intent conflict and timing can reveal limited information; unauthorized callers must not receive another owner's details. Retention and deletion must not discard unresolved storage-recovery evidence.

**Approval required.** Product must approve the retry window, exact new-versus-recovery API and user-facing messaging; privacy/legal must approve retention, linkability, account deletion and key management. The non-disclosing recovery failure and explicit fresh-key new-create behavior after expiry are settled. No retention period or compliance conclusion is proposed.

### 3 — Lease expiry and publication linearization

**Problem and failure scenario.** A worker can wait for an operation row lock until after its lease expires; another can enter publication while live but have its transaction commit after expiry. A newer worker might attempt a claim during that transaction, an old S3 request may respond after claim loss, and a commit acknowledgement can be lost. Transaction-start time is not a fresh lease check after a lock wait.

**Alternatives considered.** Checking the lease before taking the row lock or using PostgreSQL transaction-start time can authorize an already-expired worker. Requiring the eventual commit timestamp to precede lease expiry is a different, stronger deadline contract: a pre-commit application check cannot guarantee it if commit waits, and this design does not claim PostgreSQL can enforce it merely with an ordinary conditional update. A lock-serialized, live fenced transition followed by commit preserves single logical publication while giving a precise decision point.

**Settled decision and protocol.**

1. Perform all S3, filesystem and network I/O outside database transactions. Before publication, durable attempt evidence must identify the operation, attempt, generation, destination, observed size/checksum and exact S3 version; reject missing, blank or literal `null` version IDs. S3 responses and client-provided identities are not themselves a published result.
2. Begin a short PostgreSQL transaction and acquire the operation row's exclusive lock. Only after the lock is acquired, sample fresh **database wall-clock time**, not transaction-start or statement-start time sampled before the wait. Check the operation is in a permitted nonterminal state with no selected result, its stored lease token and monotonically increasing generation match the worker, and the lease expiry is strictly later than this time. Check that the persisted attempt belongs to the operation and current generation and is eligible for selection. A worker whose lease expired while waiting fails without mutation.
3. While holding that lock, perform the final conditional fenced transition selecting the exact persisted attempt and setting the operation to `COMPLETED`, rechecking state, token, generation and lease against fresh database wall-clock time at the mutation. The **successful fenced mutation while the lease is live is the authorization decision**, conditional on the same transaction committing; a rolled-back mutation authorizes nothing. Keep the operation lock through commit or rollback and make no external calls within this transaction. Database constraints and a single transactional write protect the selected attempt; future implementation must preserve matching selected metadata.
4. **Commit is the publication/visibility linearization point.** If the fenced mutation happened before expiry but commit finishes after the timestamp, that commit is allowed: the transaction continuously held the exclusive row lock, so no newer generation could acquire the operation between authorization and commit. Expiry prevents a new authorization after the deadline; it does not retroactively revoke a decision already made under the lock. Limit transaction and lock duration operationally, but a timeout is not proof of remote request cancellation. If the transaction rolls back, nothing was published.
5. A competing claimant waits for that row lock. After the publishing transaction commits, it rereads the terminal `COMPLETED` state and cannot acquire a new claim; after rollback it rereads the unchanged state and may claim only if the then-current database time, state, deadline and recovery rules permit. The generation increases on each successful new claim. If a newer claim committed first, the old token/generation or lease check fails; a late S3 response remains unselected, private recovery evidence and cannot be published by the stale worker.
6. Before commit, other transactions must not serve or report the uncommitted selection; the worker must not report success. After a successful commit, an authorized caller may learn the exact selected result, subject to separate scan/readiness/download authorization. If commit acknowledgement is uncertain, report pending/unknown rather than success or failure, then use an authoritative committed read with the appropriate owner/worker authorization and wait or retry resolution if the transaction is still in doubt. If committed, return only the selected exact attempt; if rollback is established, follow current lease and reconciliation rules. Do not repeat S3 I/O or select an alternative version merely because the acknowledgement was lost.

**Guarantees provided, if implemented and validated.** The row lock serializes publication with claims; token, generation, state and fresh-time checks fence workers that lost their claims before authorization. The committed selected result becomes visible atomically, and at most one logical result is selected. This relies on all claim and publication paths using the same lock and protected transactional rules.

**Guarantees not provided.** Lease expiry does not cancel an in-flight S3 request, prove a remote effect absent, or prohibit physical orphans. A pre-expiry fenced transition may commit after the expiry timestamp; it is not a promise that commit always occurs before expiry. No success is established by an uncommitted transition or uncertain acknowledgement. This decision is not evidence of PostgreSQL behavior or a substitute for separately authorized validation.

**Operational and privacy consequences.** Long or stuck transactions delay later claims; use reviewed lock/transaction timeouts and monitoring, without treating those timeouts as evidence about S3. Keep unselected objects private and preserve ambiguous attempt/version evidence for reconciliation; never choose the latest version solely because it is latest. Logs and alerts must not disclose object identities or personal data unnecessarily.

**ADR-009 amendment.** The accepted ADR now explicitly permits a commit after expiry only when the live fenced authorization occurred under the continuously held operation lock. It supersedes the earlier strict commit-deadline ambiguity. Concrete timeout, locking and database-validation details still require infrastructure and security review.

### Decision summary

| Decision | Settled rule | Remaining approval |
|---|---|---|
| Operation-ID authority | Separate PostgreSQL authority per environment; permanent non-reuse within that environment, not globally. | Infrastructure/security: isolation and recovery; product/privacy: historical coverage. |
| Staging and leases | Private instance-local volumes, durable 5 GiB/three-slot reservations and fenced, database-time two-minute renewable claims; expiry alone never reclaims capacity. | Infrastructure/security: identity, physical writer exclusion, recovery and renewal mechanics. |
| Lost creation response | Owner-scoped client-generated idempotency key and temporary mapping atomically committed with the operation. | Product and privacy/legal: retry window, deletion and exact API behavior. |
| Lease and publication | Live fenced mutation under the operation lock authorizes publication; commit makes it visible, even after expiry while the lock remains held. | Infrastructure/security: operational safeguards and PostgreSQL validation. |
