# ADR-007: Provider-independent LLM integration

## Status

Accepted.

## Context

Model providers vary in pricing, capability, privacy terms, structured output support and availability. Business workflows should not depend directly on one provider's API.

## Decision

Place LLM calls behind an AI-service provider abstraction with configured provider adapters. Normalize requests, timeouts, errors and structured responses where feasible, and validate outputs with Pydantic and again in the core. Configure credentials through environment variables and restrict data sent to providers to the authorized purpose. Review provider retention, training, transfer and contractual terms before use.

## Alternatives considered

- Call one provider directly throughout workflow code.
- Build a separate provider-gateway service immediately.
- Assume different providers can be swapped with identical behavior and quality.

## Consequences

Provider adapters and contract tests are required. Provider or model changes may require evaluation, configuration and updated data-processing notices; do not silently fail over to an unapproved provider.

## Trade-offs

The abstraction reduces coupling but cannot eliminate differences in quality, latency, cost, privacy or supported features. A common interface adds some implementation and testing effort.
