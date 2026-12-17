# Product requirements: Developer Career OS

## Vision and audience

Developer Career OS is a commercial, India-first, AI-powered SaaS platform that helps software developers manage and improve their careers through one journey:

**Upload resume → build career profile → discover jobs → match opportunities → tailor resume → prepare for interviews → track applications → improve career.**

The initial audience is developers in India with 1–8 years of experience, particularly Java/Spring Boot backend engineers, and full-stack, Python, and AI/ML engineers targeting SDE I, SDE II, and senior engineering roles. The product assists users' decisions; it does not guarantee job matches, interviews, or offers.

## Product modules and boundaries

| Module | Purpose and primary responsibilities | Key capabilities | Boundary |
| --- | --- | --- | --- |
| Identity and Authentication | Establish and protect user identity and sessions. | Registration, authentication, session management, access control. | Does not own career data; all other modules enforce ownership too. |
| Career Profile Management | Maintain the user's canonical, structured career information. | Edit experience, education, skills, projects and other profile details; correct parsed data. | User-controlled source of career evidence; does not claim unverified data is true. |
| Resume Intelligence | Turn resumes and verified profile evidence into useful documents. | Private upload, parsing, review, master resume and job-specific versions. | Generated changes require approval; no fabricated evidence or modification of the master. |
| Job Discovery and Job Intelligence | Present usable, lawfully obtained opportunities. | Authorized source ingestion, job details, skills and source attribution. | No unauthorized LinkedIn scraping; source rights and freshness govern availability. |
| Job Matching | Explain the fit between a profile and a job. | Match score, evidence, gaps and missing information. | Advisory, not a hiring decision; does not alter a profile or submit an application. |
| Application Management | Help users organize their own applications. | Create and update application records, statuses and interview details. | Tracking is user-controlled; no automated applications. |
| Interview Preparation | Help users prepare for opportunities. | Personalized plans and activities based on profile and job context. | Preparation only; no live interview answer assistance. |
| AI Career Assistant | Answer career questions using appropriate user-provided context. | Contextual, structured responses and guidance. | Advisory; no autonomous business-record changes, fabricated credentials, or live interview answer assistance. |
| Notifications | Inform users about relevant events. | In-product workflow and application updates; delivery preferences are a later decision. | Not a general marketing platform; MVP needs visible workflow status, not a specific notification channel. |
| Subscription and Billing | Support future commercial plans and entitlements. | Plan, billing and entitlement management when introduced. | No billing provider, payments or paid-plan implementation is required for the MVP. |

## MVP scope and acceptance criteria

The following are release acceptance criteria. All personal data and generated outputs are accessible only to their owner. Errors are visible and do not masquerade as success.

| Capability | Acceptance criteria |
| --- | --- |
| Registration and authentication | A user can register, sign in and sign out. Protected operations reject unauthenticated requests and prevent access to another user's records. Registration and authentication failures return actionable, non-sensitive errors. |
| Resume upload and parsing | An authenticated user can upload an allowed resume file to private storage and start parsing. The interface displays progress, failure, and extracted fields for review; unsupported, oversized, invalid or unsafe uploads are rejected. Allowed formats and size limits must be set and published before launch. The original upload remains unchanged. |
| Structured profile and corrections | The user can review extracted experience, education, skills and projects, correct or remove entries, and save a structured candidate profile. Parsing does not silently overwrite an existing profile; only user-confirmed changes are persisted. |
| Job discovery | A user can browse and view jobs from configured authorized sources, including source attribution and a link or other permitted source reference. The system respects source permissions and removal/expiry requirements; if no source is available, it reports that rather than inventing jobs. |
| Explainable matching | For a selected job and profile, the user can request a score and see the evidence, relevant gaps and missing or unknown information behind it. The score is associated with the inputs and scoring-method version used; missing information is not presented as verified absence. A failed match reports failure, not a fabricated score. |
| Tailored resume | For a selected job, the user can generate a proposed resume using their career profile as evidence, review changes and explicitly approve or reject them. Approval saves a separate job-specific version; rejection, failure or abandonment does not change the master resume or create a finalized version. Claims without supporting profile evidence are excluded or flagged for user correction, never invented; unresolved flagged claims cannot be finalized. |
| Application tracking | A user can create, view and update an application and its status for a job, and record or update interview details. Tracking does not submit an application to an employer. |
| Interview preparation | A user can request, view and manage a personalized preparation plan with actionable activities grounded in their profile and selected job or application. Workflow failures are visible; no live interview answer assistance is provided. |
| AI career assistant | A user can ask a career question and receive a validated, readable response grounded in the context actually supplied, with uncertainty or missing context identified where relevant. The assistant does not directly edit business records or claim to have performed unapproved actions. |
| Workflow transparency | For an asynchronous AI request, the user can see its current state and a failure indication if applicable. Resume generation exposes a reviewable proposal while waiting for approval, and cannot finalize it without explicit approval. |

## Explicitly out of MVP

Automated job applications, unauthorized LinkedIn scraping, live interview answer assistance and recruiter marketplace features are excluded. Subscription payments and a particular external notification channel are not MVP requirements. Job-source partnerships and commercial terms must be established separately.

## Non-functional requirements and release gates

- **Security and privacy:** enforce authentication and authorization on every private operation, encrypt traffic and stored personal data, use private object storage, validate uploads, and manage secrets outside source control. Redact personal data and credentials from logs. Apply least privilege between services and to storage.
- **Consent and purpose limitation:** explain the purposes of collection, parsing, matching, AI processing, and any third-party transfers before the relevant processing; record and respect applicable consent and choices. Do not repurpose personal data for model training without a separate, valid authorization. Determine the appropriate legal basis and disclosures with counsel.
- **India privacy:** Indian Digital Personal Data Protection (DPDP) compliance is a product requirement. Obtain appropriate legal review of applicability, notices, consent, rights, cross-border transfers, retention and operational obligations before launch; do not treat this document as a compliance certification.
- **Data retention and deletion:** define and disclose retention periods per data category, including uploaded files, generated drafts, logs and backups, before launch. Provide a deletion request path and implement deletion or documented expiration of personal data across primary stores, derived data, vendors and backups, subject to lawful holds and legal requirements. Track completion and communicate applicable exceptions and timing.
- **Reliability:** durable AI execution state must survive process restarts; retries must not duplicate finalized results. A failed dependency must produce an observable failure or recoverable pending work, not a success-shaped response.
- **Scalability:** scale the stateless API and AI service independently, bound concurrent work and protect shared storage; validate capacity against expected load before release.
- **Observability:** collect correlated traces, metrics and structured logs across services using OpenTelemetry and Grafana; avoid logging resume content, prompts, secrets or other personal data by default. Alert on failures, backlog and dependency health.
- **Performance:** measure interactive API latency and AI workflow completion time separately; show progress for long operations. Agree and test numerical latency, concurrency and availability objectives before launch rather than treating unmeasured targets as guarantees.
- **Maintainability and testability:** enforce module boundaries and migrations; test domain rules, authorization, AI output validation, source integrations, approval and failure/retry behavior. CI must run relevant checks.
- **Accessibility:** target WCAG 2.2 AA for MVP user journeys, including keyboard operation, visible focus, labels, accessible errors and status announcements; verify with automated and manual checks.

## Open product decisions

Define allowed resume formats and size limits, score rubric and calibration, legal retention periods and deletion timelines, launch service objectives, supported languages and notification channels. Confirm authorized job sources, user notice and consent flows, payment scope beyond MVP, and legal requirements with the relevant owners.
