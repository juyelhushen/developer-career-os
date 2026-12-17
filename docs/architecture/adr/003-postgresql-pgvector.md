# ADR-003: PostgreSQL with pgvector

## Status

Accepted.

## Context

The platform needs transactional career data, durable execution state and potentially semantic similarity search, while minimizing operational complexity.

## Decision

Use PostgreSQL as the core system of record with pgvector available for embeddings and similarity retrieval. Use Flyway for core schema migrations. Treat embeddings as potentially personal derived data, subject to access control, retention and deletion. Vector similarity alone is not an explainable match score.

## Alternatives considered

- PostgreSQL without vector support, adding semantic retrieval later.
- A separate dedicated vector database alongside a relational database.

## Consequences

Relational records and vector data can be governed and backed up within the same database system. Indexing, embedding models, scoring methods, capacity and performance require measurement and versioning where relevant.

## Trade-offs

Fewer systems simplify operations and consistency, but a shared database couples vector and transactional workloads. A dedicated vector system may be appropriate later if measured needs justify its additional complexity.
