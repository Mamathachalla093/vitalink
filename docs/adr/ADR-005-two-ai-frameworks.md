# ADR-005: Spring AI and LangChain4j behind one `CopilotEngine` port

**Context.** Both frameworks are mature in the Java ecosystem. Spring AI integrates with Boot auto-configuration,
observability and the `VectorStore` abstraction. LangChain4j offers declarative `AiServices`, a rich RAG
augmentor pipeline and more splitters and stores.

**Decision.** Both are implemented behind `CopilotEngine`, with the system prompt and tools shared (one
`PatientContextTools` class carries both frameworks' `@Tool` annotations). The engine is selectable per request.

**Consequences.** Real A/B comparison on identical data and no lock-in. The cost is two vector tables and
ingesting each document twice, which is acceptable at knowledge-base scale.
