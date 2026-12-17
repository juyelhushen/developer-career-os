# ADR-001: Modular monolith for the core backend

## Status

Accepted.

## Context

The MVP has several related business domains but no demonstrated need for independently deployed core services. The product must preserve clear ownership and user-data authorization as it grows.

## Decision

Build the Java 21+ core as a Spring Boot modular monolith, using Spring Security, Spring Data JPA, Maven, Flyway and OpenAPI/Swagger. Define explicit module interfaces and ownership, and enforce business validation and persistence in the core. Deploy the Python AI service separately as described in [ADR-002](002-python-ai-service.md).

## Alternatives considered

- Independently deployed microservices for each business domain.
- A single undifferentiated application without module boundaries.

## Consequences

The core has one deployment and database migration lifecycle. Module boundaries need architectural tests and code review; extraction remains possible if justified by operational evidence.

## Trade-offs

The approach reduces operational complexity and supports consistent transactions, but core modules cannot scale or deploy independently. An undisciplined monolith can become tightly coupled.
