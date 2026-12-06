# ADR-001: Modular monolith organised by bounded context

**Status:** Accepted

**Context.** Five or six bounded contexts, one team at first, and a regulated domain where every deployable unit
adds validation overhead.

**Decision.** Ship one Spring Boot deployable, with one package per bounded context. Contexts share no tables
and communicate only through domain events on Kafka (or by calling another context's application service, never
its repository).

**Consequences.** Simple operations and a single release to validate. Any context (telemetry ingestion is the
first candidate) can be extracted into its own service by moving its package and keeping its topics. This
follows SAFe's guidance to build architectural runway only where it's needed.
