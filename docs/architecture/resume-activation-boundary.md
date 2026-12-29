# Resume activation boundary

Activation is deliberately outside F2-09A-R2. The following prerequisites
must all be true before a later activation implementation is allowed to replace
the current slot:

1. The staged original or generated updated artifacts are valid and fully stored.
2. The complete original artifact set or complete updated PDF/DOCX artifact set
   exists and references valid `document_storage_objects`.
3. Structured extraction or generation content has been validated and explicitly
   confirmed by the user.
4. The caller supplies the expected slot version.
5. The replacement of `current_resume_slots` and its artifact/document references
   is performed in one database transaction.
6. The previous current document is retired, with its storage cleanup handled
   only through the existing compensation and reconciliation rules.

No extraction, confirmation, automatic activation or approval workflow is
introduced by this remediation. Reconciliation must never be used as activation.
