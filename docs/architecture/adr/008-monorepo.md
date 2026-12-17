# ADR-008: Monorepo repository structure

## Status

Accepted.

## Context

The frontend, Java core, Python AI service, infrastructure and contracts will evolve together, particularly during MVP development.

## Decision

Keep the product in one repository with clearly separated frontend, backend, AI service, infrastructure and documentation areas. Use GitHub Actions for checks appropriate to changed components and cross-service contracts. Use Docker and Docker Compose for local integration as appropriate. Do not create application source or pin dependency versions until implementation and compatibility verification begin.

## Alternatives considered

- Separate repositories for each deployable component.
- A monorepo without component ownership or isolated build boundaries.

## Consequences

Cross-component changes and documentation can be reviewed together. Component-specific ownership, builds, dependencies and deployment lifecycles must remain explicit; one repository does not imply one deployment.

## Trade-offs

A monorepo simplifies coordinated changes but can increase CI scope and requires discipline around access, ownership and build isolation. Separate repositories may offer stronger administrative separation at the cost of coordination.
