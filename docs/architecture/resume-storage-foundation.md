# Resume storage foundation

The internal `ResumeObjectStorage` boundary is not an upload API and does not create resume versions. Storage is disabled by default with no implicit provider; disabled operations fail explicitly. Local development can opt in with the `dev` or `test` profile and `app.resume.storage.enabled=true` plus `app.resume.storage.provider=memory`. The memory provider is refused if any active profile is not `dev` or `test`, including mixed production profiles. Production must explicitly set `app.resume.storage.enabled=false` for disabled mode, or enable storage with a supported provider and its required configuration.

Enabled `S3` creates a Spring-managed AWS SDK v2 client using the default credentials provider chain, but **no S3 adapter exists**. Storage operations continue to fail with `STORAGE_UNAVAILABLE`, and startup logs a warning; there is no fallback to memory. No scanner or download signing is implemented.

Configuration under `app.resume.storage`:

| Property | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Selects enabled or disabled storage; production must set this explicitly. |
| `provider` | unset | Explicitly select `MEMORY` or `S3` when enabled. |
| `max-file-size` | `10485760` | Maximum observed bytes; 1 to 10 MiB. |
| `allowed-formats` | `PDF,DOCX` | Nonempty subset of supported formats. This does not validate document content. |
| `quarantine-prefix` | `quarantine/` | Internal generated-key namespace. |
| `verified-prefix` | `verified/` | Separate non-overlapping namespace. |
| `s3.region` | unset | Syntactically valid AWS region, required for enabled S3. |
| `s3.bucket` | unset | Syntactically valid S3 bucket name, required for enabled S3. |
| `staging.max-disk-bytes` | `5368709120` | Initial staging quota, at most 5 GiB and at least the maximum file size. |
| `staging.max-concurrent-operations` | `3` | Initial concurrent staging limit, between 1 and 3. |

No AWS credentials or production bucket names are configured here. The staging settings are validated but **not enforced**: staging is not implemented. Future staging must enforce aggregate limits across processes sharing a volume as required by [ADR-009](adr/009-storage-operation-reliability.md). The old `nextrole.storage.s3` namespace and `app.resume.storage.region` are rejected; migrate existing settings to the table above. Future adapters must fail closed on invalid configuration and implement the same contract without relying on client-supplied content lengths.

Writes take ownership of and close the input stream, even on failure. The memory adapter streams at most the configured limit plus one byte, calculates SHA-256 from the bytes consumed, optionally compares the caller's expected checksum, and publishes only after successful reading and close. A read returns an exact-version stream that the caller must close. A failed local transfer leaves no visible object; callers may retry using the same random UUID. A successful operation ID cannot be reused, even after temporary deletion: duplicates fail rather than overwrite. The caller can reconcile a completed write via `findQuarantine`, which returns metadata including the exact provider-assigned version. For a future remote provider, an unavailable response may mean publication succeeded but its acknowledgement was lost; reconcile before retrying. Object identity and metadata are internal only; generated keys contain random UUIDs, never filenames or email addresses.

Promotion copies an exact quarantine version to a separately generated verified identity and refuses duplicate destinations; callers can reconcile a completed promotion with `findVerified`. Promotion does **not** scan or verify document safety: a future workflow must authorize it only after successful fail-closed validation and scanning. Temporary deletion accepts only exact quarantine identities. Neither this adapter nor its metadata grants a public URL.

The local adapter stores data in process memory, loses everything at restart, serializes writes and caps retained logical object bytes at 32 MiB and used identities at 4096. It buffers only bounded objects, but stream buffers, copies, and streams held open after deletion can temporarily use additional heap. It is not durable, distributed, suitable for production, or an S3 behavioral emulator. PDF/DOCX structural validation, malware scanning, object-version pinning in real S3, durable retry reconciliation, cleanup, and retention remain future work.

A future provider must independently implement atomic create-only publication and durable operation-ID reuse protection, including after deletion; ordinary S3 versioning or a reusable URL alone does not provide this contract. Its reconciliation must return the actual S3-assigned version, not assume a version ID can be predicted from the operation ID.

V8 adds persistence tables for operations and attempts. The selected result identity is normalized into the selected attempt; a composite foreign key requires that attempt to belong to the same operation and have `SELECTED` state. The migration does not implement reservation, transitions, fencing, reconciliation, or retention. Operation and destination uniqueness apply while records exist; permanent tombstones and safe deletion/minimization remain future privacy-reviewed work. The database does not check that operation-level checksum and size match selected-attempt metadata; a future transactional workflow must enforce that invariant.
