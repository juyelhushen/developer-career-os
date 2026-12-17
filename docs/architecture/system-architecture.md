# System architecture

## Scope and principles

The core backend is a **modular monolith**, with a separately deployed AI service. Modules have explicit ownership and interact through internal interfaces; they are not independently deployed microservices. Start without Kafka: durable asynchronous work uses PostgreSQL, and a broker is considered only when demonstrated workload warrants it. Configuration is supplied through environment variables; Flyway owns core database schema migrations. Pin dependency versions only at implementation after compatibility verification.

```mermaid
flowchart LR
    Browser["React + TypeScript + Vite"] -->|"HTTPS"| Core["Java core: Spring Boot modular monolith"]
    Core -->|"Authenticated service API"| AI["Python FastAPI + LangGraph AI service"]
    Core --> DB[("PostgreSQL + pgvector")]
    Core --> Cache[("Redis")]
    Core --> Storage[("Private S3-compatible storage")]
    Core --> Sources["Authorized job sources"]
    AI --> LLM["LLM provider abstraction"]
    LLM --> Providers["Configured LLM providers"]
    Core -. telemetry .-> Obs["OpenTelemetry + Grafana"]
    AI -. telemetry .-> Obs
```

The core uses Java 21+, Spring Boot, Spring Security, Spring Data JPA, Maven, Flyway and OpenAPI/Swagger. The AI service uses Python 3.12+, FastAPI, LangGraph, Pydantic and Pytest. PostgreSQL with pgvector, Redis, private S3-compatible object storage, Docker and Docker Compose support the system; GitHub Actions runs CI. OpenTelemetry and Grafana provide observability. Docker Compose is a development/integration deployment option, not a production availability design.

## Ownership and integration

| Component | Responsibility and boundary |
| --- | --- |
| Frontend | Authenticated user journeys, review/edit screens, application tracking and execution status; never holds provider secrets. |
| Java core | Authentication and authorization, business rules, module APIs, job-source integration, durable execution coordination, validation and all business persistence. Spring Security protects public and service endpoints. |
| Python AI service | Runs AI workflows and validates structured inputs and outputs with Pydantic. It receives only authorized, purpose-limited context from the core, calls configured providers, and returns proposals or results; it has no direct access to core business records or database credentials. |
| PostgreSQL / pgvector | Source of truth for relational business records and durable workflow state; optional embeddings support similarity retrieval, not a substitute for authorization or explainability. |
| Redis | Optional caching and coordination where justified; never the sole source of truth for business records or workflow state. |
| Private object storage | Holds uploaded originals and finalized or staged documents under server-controlled keys; it is not publicly browsable. Database metadata is owned by the core. |
| Authorized sources | Provide job data only under permitted terms; ingestion respects attribution, refresh, expiry and deletion requirements. No unauthorized LinkedIn scraping. |

Core module boundaries follow the [product module definitions](../prd/product-requirements.md#product-modules-and-boundaries). Job sources and skills can be shared reference data; candidate profiles, resumes, matches, applications, interviews, plans and executions are user-scoped. The core verifies ownership and relationships on every request and when invoking the AI service. All service-to-service traffic is encrypted and authenticated; the precise credential mechanism is a deployment decision. Do not trust user identifiers or generated output without server-side checks.

## AI design

The initial LangGraph nodes or subgraphs are **CareerOrchestrator**, **CareerProfileAgent**, **JobDiscoveryAgent**, **JobMatchingAgent**, **ResumeAgent**, **InterviewStrategyAgent**, and **CareerAssistantAgent**. They are logical components inside the AI service, not separate services. CareerOrchestrator selects and coordinates the appropriate workflow. JobDiscoveryAgent may interpret authorized source data or search intent; only the core accesses configured job integrations, and source permissions remain authoritative.

Inputs and outputs use versioned structured contracts. Pydantic validates AI-service outputs; the Java core independently validates contract, ownership, business constraints, evidence and allowed state transitions before displaying or persisting results. Invalid or unsupported outputs fail explicitly; untrusted resumes, job descriptions and provider responses are data, not instructions. The provider abstraction isolates model-specific calls, timeouts and structured-response handling; it does not assume providers have identical privacy, output or reliability properties.

ResumeAgent uses the user's career profile as evidence, never invents employment history, skills or achievements, and returns a proposal with references to supporting profile data. The core checks that references are valid and owned by the user; reference validation alone cannot prove a claim is faithful, so unsupported or ambiguous claims must be excluded or flagged for user correction and the user reviews all proposed changes. Unresolved flagged claims cannot be finalized. The original upload and master resume remain unchanged. After explicit approval, the core saves a separate job-specific version. If the underlying profile, master or job changes while a proposal awaits approval, the core detects stale input and requires regeneration rather than silently finalizing it.

## Asynchronous execution and approval

The core creates an `AgentExecution` and dispatches durable work using PostgreSQL, without introducing a broker. A core worker claims pending work transactionally, with a bounded lease and attempt identifier, and calls the AI service. Expired claims are recoverable; only the current attempt can commit its result. Retries are bounded and failure is visible. Idempotency at request and finalization boundaries prevents duplicate executions or finalized versions on retry. The core persists state and user-owned output; the AI service does not write business data.

The supported states are `PENDING`, `RUNNING`, `WAITING_FOR_APPROVAL`, `COMPLETED`, and `FAILED`:

- `PENDING → RUNNING` on a successful claim; a recoverable failed or expired attempt can return to `PENDING` for a bounded retry.
- `RUNNING → WAITING_FOR_APPROVAL` when a resume proposal is ready. `RUNNING → COMPLETED` is permitted for workflows not requiring approval; `RUNNING → FAILED` applies on terminal failure.
- `WAITING_FOR_APPROVAL → COMPLETED` only after explicit approval and successful finalization; rejection, expiration or an unrecoverable finalization error transitions to `FAILED` with a reason. Abandonment never implies approval. A stale proposal must be rejected or regenerated as a new execution.
- State changes and finalization are conditional and atomic in the database; document creation must be coordinated with object storage so retries cannot publish duplicates or expose partially finalized results. Unreferenced staged objects are cleaned up under a defined retention policy.

Execution records retain status, timestamps, workflow/contract version, attempt metadata and safe failure details. Polling is the initial client status mechanism. Review payloads and staged artifacts are private and subject to retention and deletion controls.

## Security, operations and quality

Encrypt traffic and storage; authenticate service calls, isolate credentials, validate file type and size and scan uploads before processing. Use server-generated object keys and time-limited, authorized access where direct transfer is used. Do not log personal data, documents, prompts or secrets by default. Limit provider data to the minimum needed and contractually address retention, training and transfers. Treat provider and source content as untrusted; enforce tool and data access in code, not in prompts.

GitHub Actions should run module, integration, contract and security checks; test durable claims, retries, ownership and approval under concurrency. Instrument correlated requests and execution IDs with OpenTelemetry, visualize and alert in Grafana, and monitor errors, queue age and provider latency. Back up PostgreSQL and object data, test restoration, and reconcile orphaned objects. Define recovery objectives, retention/deletion procedures and service objectives before launch. Follow the [privacy and non-functional requirements](../prd/product-requirements.md#non-functional-requirements-and-release-gates).

## Repository structure

The monorepo will keep `frontend\`, `backend\`, `ai-service\`, infrastructure configuration and `docs\` in clear ownership boundaries when implementation begins. These directories are proposed, not existing application code. See [ADR-008](adr/008-monorepo.md).

## Open implementation decisions

Before implementation or release, settle the user authentication and session mechanism, service credential mechanism, authorized job-source integrations, matching rubric and embedding use, upload formats and scanning approach, retry/lease and approval-expiration limits, object-finalization recovery protocol, and idempotency-key lifetime. Define capacity and recovery objectives, provider and data residency choices, and retention and deletion timelines with product, operations and legal owners. No dependency versions are selected until compatibility is verified during implementation.
