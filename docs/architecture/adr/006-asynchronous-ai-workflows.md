# ADR-006: Asynchronous execution for long-running AI workflows

## Status

Accepted.

## Context

AI and provider calls can outlast an interactive request or fail transiently. Resume generation also pauses for user approval.

## Decision

Use core-owned durable `AgentExecution` records and PostgreSQL-backed work claiming for long-running AI workflows. A core worker transactionally claims work with a lease and attempt identifier, calls the separate AI service, and conditionally persists validated results. Recover expired claims, bound retries, expose safe failure details, and make request and finalization operations idempotent. Only the current attempt may commit a result. Clients poll execution status initially. Do not introduce Kafka unless a demonstrated asynchronous workload justifies it.

The lifecycle is `PENDING → RUNNING → WAITING_FOR_APPROVAL → COMPLETED / FAILED` for resume proposals. Non-approval workflows can move directly from `RUNNING` to `COMPLETED`; terminal errors move to `FAILED`, and recoverable attempts may return to `PENDING`. Rejection or expiration of a proposal ends in `FAILED` with a reason; abandonment is not approval.

## Alternatives considered

- Keep all AI work in synchronous HTTP requests.
- Use Redis as the sole durable work record.
- Introduce Kafka or a separate message broker immediately.

## Consequences

The core must implement transactional claims, lease recovery, bounded retries, state checks, monitoring and cleanup. Object storage and database finalization require explicit crash recovery. Provider calls may happen more than once, so duplicate side effects and cost must be controlled; idempotency does not guarantee exactly-once external calls.

## Trade-offs

PostgreSQL avoids a new infrastructure dependency and survives worker restarts, but polling and contention may limit throughput. A broker can be evaluated when measurements justify the additional operational complexity.
