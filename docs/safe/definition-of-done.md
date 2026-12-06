# Definition of Done (team level)

- [ ] Acceptance criteria met and demoed to the PO in the iteration review
- [ ] Unit tests for domain logic; integration test for any new event flow (Testcontainers)
- [ ] Requirement ID linked from the test name or Javadoc (traceability for the design history file)
- [ ] GraphQL schema change is additive or goes through a deprecation cycle (CI schema diff is green)
- [ ] No PHI in logs, metrics labels, traces or notification payloads
- [ ] New endpoints carry `@PreAuthorize` and tenant scoping; PHI reads are audited
- [ ] Metrics and alerts exist for new failure modes; dashboards updated
- [ ] SAST, dependency and container scans pass with no new high or critical findings
- [ ] ADR written for any significant architectural decision
- [ ] Merge request reviewed by at least one engineer (two for clinical rules, including the clinical safety officer)

## Code review checklist
Correctness & invariants · tenant isolation · idempotency for consumers · transaction boundaries ·
N+1 queries · error mapping · test quality · naming & readability · docs updated
