# ADR-002: Separate Python AI service using LangGraph

## Status

Accepted.

## Context

AI workflows benefit from the Python ecosystem and need a different runtime and scaling profile from the transactional Java core. Business-data ownership must remain unambiguous.

## Decision

Deploy one Python 3.12+ FastAPI AI service using LangGraph, Pydantic and Pytest. CareerOrchestrator, CareerProfileAgent, JobDiscoveryAgent, JobMatchingAgent, ResumeAgent, InterviewStrategyAgent and CareerAssistantAgent are nodes or subgraphs, not separate services. The core sends minimum necessary context over an authenticated, encrypted API and owns all business validation and persistence. The AI service has no core business database credentials.

## Alternatives considered

- Implement all AI orchestration in Java inside the core.
- Deploy each agent as an independent microservice.

## Consequences

The services need versioned, validated contracts, independent deployment and correlated observability. AI outputs are proposals or results, not authorized database mutations. Provider integration follows [ADR-007](007-provider-independent-llm.md).

## Trade-offs

Python enables specialized AI tooling and independent scaling, but adds a network boundary, operational overhead and contract failure modes. Separate agents would add complexity without a demonstrated need.
