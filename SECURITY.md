# Security policy

VitalLink is a demonstration project with **synthetic data only**. Please don't put real patient data in it.

**Reporting:** open a private security advisory on GitHub (Security → Report a vulnerability). Don't open a public issue.

**Built-in controls:** OAuth2/JWT resource server with RBAC; tenant isolation on every query; PHI access, AI query
and domain-event audit trail (MongoDB); PHI redaction before LLM calls; minimum-necessary notification payloads;
GraphQL depth/complexity limits; per-user LLM rate limiting; non-root, read-only-filesystem containers; restricted
Pod Security; SAST, secret, dependency and container scanning in CI; Dependabot.
