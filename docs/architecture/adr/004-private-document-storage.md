# ADR-004: Private S3-compatible document storage

## Status

Accepted.

## Context

Resumes and generated documents contain sensitive personal data and should not be stored as public assets or exposed through predictable URLs.

## Decision

Store uploaded originals, staged documents and finalized document objects in private S3-compatible storage, with metadata and ownership controlled by the Java core. Encrypt stored data and traffic, use server-generated keys, validate and scan uploads, and grant only scoped, time-limited access when direct transfer is used. Retain the original and master separately from job-specific versions.

## Alternatives considered

- Store document bytes directly in PostgreSQL.
- Use a public bucket or publicly accessible document URLs.
- Store documents on a local application filesystem.

## Consequences

Storage permissions, keys, cleanup, backups and deletion must be managed explicitly. Since object storage and database commits are not one transaction, finalization and orphan cleanup must be retry-safe, and partial versions must not be exposed.

## Trade-offs

Object storage is suitable for private files and independent capacity, but adds a consistency boundary and operational responsibility. Private access controls impose complexity that public URLs cannot safely avoid.
