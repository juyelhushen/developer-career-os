# Domain model

## Conventions and ownership

This is the initial conceptual model, not a physical schema. Identifiers, audit timestamps, indexes and detailed field types are implementation decisions. `User` owns private career data; every access and relationship change must be authorized against that owner. `Job`, `JobSource` and the `Skill` vocabulary are shared reference data, not evidence that a particular user possesses a skill. Cross-user links are invalid. PostgreSQL schema changes are managed with Flyway.

An application and its optional match must refer to the same job and user. A preparation plan can refer to a job, an application, or both; if both are present they must agree. Each resume version is attached to one resume and one target job; the execution that produced it belongs to the same user. A match, plan or generated version records enough input revision and method information to explain what it was based on; later edits do not silently rewrite history.

## Entities

| Entity | Meaning and essential data |
| --- | --- |
| User | Account identity, authentication state and privacy choices; owns private data. Authentication secrets are handled separately and securely. |
| CandidateProfile | At most one canonical editable career profile per user, with revision information and user-confirmed structured facts. |
| Experience | Profile employment history, including employer, role, dates and user-confirmed details. |
| Education | Profile education, including institution, qualification and dates where provided. |
| Skill | Shared normalized skill identity; does not itself assert user proficiency. |
| CandidateSkill | Association between a profile and skill, with user-confirmed details or proficiency where provided. |
| Project | User-confirmed project facts and achievements belonging to a profile. |
| Resume | User-owned master resume and original-upload metadata, with private object references and revisions. The original upload is immutable; master changes are explicit user actions. |
| ResumeVersion | A finalized job-specific resume, linked to its master, target job, approved execution, evidence and input revisions. A proposal is not a finalized version. |
| Job | An opportunity with source reference, permitted metadata, status and freshness. A job may have multiple applications or matches across users. |
| JobSource | Authorized source and its attribution, access and data-use terms. |
| JobSkill | Association between a job and a skill, optionally distinguishing required and preferred skills when supported by the source. |
| JobMatch | User-owned result for a profile and job, including score, explanation, evidence, gaps, unknowns, input revisions and scoring-method version. |
| Application | User-owned tracking record for a job, status and optional match; it is not proof of submission. |
| Interview | Interview details and scheduling information for an application. |
| PreparationPlan | User-owned personalized plan, linked to a profile and optionally to a job and/or application, with input revisions. MVP generation uses a selected job or application. |
| PreparationActivity | Actionable item in a preparation plan, with user-manageable progress. |
| AgentExecution | User-owned durable workflow record: type, state, input references/revisions, attempts, timestamps, output/proposal reference and safe failure reason. It does not grant the AI service direct database access. |

An execution's typed input/output references depend on its workflow and are validated by the core. For resume generation the pending proposal and evidence are private execution data or private staged objects; only approval creates a finalized `ResumeVersion`. Invalidation, rejection and failed generation never modify the master. Per-type reference integrity, ownership and deletion rules must be enforced even where not all associations are shown in the conceptual diagram.

## Relationships

```mermaid
erDiagram
    USER ||--o| CANDIDATE_PROFILE : owns
    CANDIDATE_PROFILE ||--o{ EXPERIENCE : contains
    CANDIDATE_PROFILE ||--o{ EDUCATION : contains
    CANDIDATE_PROFILE ||--o{ PROJECT : contains
    CANDIDATE_PROFILE ||--o{ CANDIDATE_SKILL : has
    SKILL ||--o{ CANDIDATE_SKILL : identifies
    USER ||--o{ RESUME : owns
    RESUME ||--o{ RESUME_VERSION : has
    JOB ||--o{ RESUME_VERSION : targets
    JOB_SOURCE ||--o{ JOB : supplies
    JOB ||--o{ JOB_SKILL : requires_or_prefers
    SKILL ||--o{ JOB_SKILL : identifies
    CANDIDATE_PROFILE ||--o{ JOB_MATCH : receives
    JOB ||--o{ JOB_MATCH : matched_to
    USER ||--o{ APPLICATION : owns
    JOB ||--o{ APPLICATION : tracks
    JOB_MATCH o|--o{ APPLICATION : informs
    APPLICATION ||--o{ INTERVIEW : includes
    USER ||--o{ PREPARATION_PLAN : owns
    CANDIDATE_PROFILE ||--o{ PREPARATION_PLAN : informs
    JOB o|--o{ PREPARATION_PLAN : targets
    APPLICATION o|--o{ PREPARATION_PLAN : contextualizes
    PREPARATION_PLAN ||--o{ PREPARATION_ACTIVITY : contains
    USER ||--o{ AGENT_EXECUTION : requests
    AGENT_EXECUTION ||--o| RESUME_VERSION : produces_after_approval
```

`AGENT_EXECUTION ||--o| RESUME_VERSION` means each finalized version has one producing execution and an execution produces at most one finalized version. Resume versions exist only after approval. Other workflow results are linked through validated execution references rather than implying every execution produces a resume.

## State and data lifecycle

Execution transitions and retry semantics are defined in [system architecture](system-architecture.md#asynchronous-execution-and-approval). Application and interview state vocabularies remain product decisions; do not infer real-world submission or interview outcomes from tracking changes. Explicit profile edits increment a revision so stale proposals can be detected before approval.

Delete user-owned records, execution payloads, private objects, derived embeddings and relevant provider-held data according to the approved retention policy and legal obligations. Shared jobs and skills do not become user-owned simply because a deleted user referenced them; remove user-specific associations. Backup expiry, legal holds, deletion confirmation and third-party deletion are operational requirements, not implied by database cascades alone.
