# ADR-004: Hybrid retrieval (pgvector + Postgres full text) fused with RRF

**Context.** Clinical and device questions mix semantic phrasing ("the oximeter can't send readings") with exact
tokens ("E-07", "Err 5", LOINC codes, model numbers). Dense embeddings handle the first well and often blur the
second.

**Decision.** Run dense (HNSW, cosine) and lexical (`tsvector` + `websearch_to_tsquery`) retrieval in the same
Postgres, filtered by tenant, and fuse the two rankings with Reciprocal Rank Fusion (k = 60). RRF needs no score
calibration. An LLM listwise reranker then keeps the top 6 of about 20 candidates.

**Consequences.** No extra search cluster, and backups and access control stay in one place. Retrieval quality
is measured per mode (dense, lexical, hybrid) on a golden set in CI.
