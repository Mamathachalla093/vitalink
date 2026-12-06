-- Clinical knowledge base for the RAG copilot (device IFUs, care protocols, SOPs)
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Spring AI PgVectorStore table (768 dims = nomic-embed-text).
-- A generated tsvector column adds lexical search so we can run HYBRID retrieval
-- (dense vectors + BM25-style full text) and fuse the rankings with RRF.
CREATE TABLE IF NOT EXISTS vector_store (
    id        UUID DEFAULT uuid_generate_v4() PRIMARY KEY,
    content   TEXT,
    metadata  JSON,
    embedding VECTOR(768),
    content_tsv TSVECTOR GENERATED ALWAYS AS (to_tsvector('english', coalesce(content, ''))) STORED
);
CREATE INDEX IF NOT EXISTS ix_vector_store_hnsw ON vector_store USING HNSW (embedding vector_cosine_ops);
CREATE INDEX IF NOT EXISTS ix_vector_store_tsv  ON vector_store USING GIN (content_tsv);

-- Registry of ingested source documents (versioning + re-ingestion support)
CREATE TABLE knowledge_document (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL,
    title           VARCHAR(255) NOT NULL,
    doc_type        VARCHAR(40)  NOT NULL,   -- DEVICE_IFU, CARE_PROTOCOL, SOP, FAQ
    chunking        VARCHAR(30)  NOT NULL,   -- FIXED_TOKEN, RECURSIVE, SECTION_AWARE
    chunk_count     INT          NOT NULL,
    checksum        VARCHAR(64)  NOT NULL,
    ingested_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_knowledge_checksum UNIQUE (tenant_id, checksum)
);
