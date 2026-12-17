# ADR-005: Human approval for generated resumes

## Status

Accepted.

## Context

Generated resume text can misrepresent a user's career. Users need control over claims made in their name and must retain an unmodified master.

## Decision

Generate a reviewable job-specific proposal grounded in the user's career profile, with evidence references. Do not invent employment history, skills or achievements; exclude or flag unsupported or ambiguous claims for correction. Unresolved flagged claims cannot be finalized. The core validates references and ownership, but reference validity alone does not establish semantic truth. Require explicit user approval of the reviewed proposal before the core finalizes a separate version. Preserve the master and original upload. Check input revisions at approval; stale proposals require regeneration.

## Alternatives considered

- Automatically save generated versions without review.
- Directly overwrite the master resume.
- Rely solely on model instructions or evidence links to prevent inaccuracies.

## Consequences

The workflow has a durable `WAITING_FOR_APPROVAL` state and an auditable approval/finalization boundary. Rejection, failure and abandonment do not finalize a version. The user can correct their profile and regenerate.

## Trade-offs

Review increases user effort and latency, and cannot guarantee every claim is accurate, but it reduces uncontrolled changes and gives users meaningful control. The system must retain private proposals only as long as permitted.
