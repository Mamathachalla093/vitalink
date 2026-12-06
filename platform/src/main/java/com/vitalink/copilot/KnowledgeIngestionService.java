package com.vitalink.copilot;

import com.vitalink.copilot.rag.Chunk;
import com.vitalink.copilot.rag.ChunkingStrategy;
import com.vitalink.shared.TenantContext;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Write path of RAG: parse (Apache Tika: PDF, DOCX, HTML, MD) → chunk → embed → index,
 * into BOTH vector stores so the Spring AI and LangChain4j pipelines are comparable.
 * Idempotent per (tenant, content checksum).
 */
@Service
public class KnowledgeIngestionService {
    private final VectorStore springAiStore;
    private final EmbeddingStore<TextSegment> lc4jStore;
    private final EmbeddingModel lc4jEmbeddings;
    private final JdbcTemplate jdbc;

    public KnowledgeIngestionService(VectorStore springAiStore, EmbeddingStore<TextSegment> lc4jStore,
                                     EmbeddingModel lc4jEmbeddings, JdbcTemplate jdbc) {
        this.springAiStore = springAiStore;
        this.lc4jStore = lc4jStore;
        this.lc4jEmbeddings = lc4jEmbeddings;
        this.jdbc = jdbc;
    }

    public record IngestionReport(String title, String chunking, int springAiChunks, boolean skippedDuplicate) {}

    public IngestionReport ingest(Resource file, String title, String docType, String chunking) {
        String text = new TikaDocumentReader(file).get().stream().map(Document::getText).collect(Collectors.joining("\n"));
        return ingestText(text, title, docType, chunking);
    }

    public IngestionReport ingestText(String text, String title, String docType, String chunking) {
        String tenant = TenantContext.current();
        String checksum = sha256(text);
        Integer existing = jdbc.queryForObject(
                "SELECT count(*) FROM knowledge_document WHERE tenant_id = ? AND checksum = ?", Integer.class, tenant, checksum);
        if (existing != null && existing > 0) return new IngestionReport(title, chunking, 0, true);

        // Pipeline 1: our own chunker → Spring AI VectorStore (pgvector)
        ChunkingStrategy strategy = ChunkingStrategy.of(chunking);
        List<Chunk> chunks = strategy.split(text);
        List<Document> docs = chunks.stream().map(c -> new Document(c.text(), metadata(tenant, title, docType, c))).toList();
        springAiStore.add(docs);

        // Pipeline 2: LangChain4j recursive splitter (paragraph → sentence → word) → LC4J pgvector store
        var lcDoc = dev.langchain4j.data.document.Document.from(text,
                Metadata.from(Map.of("tenantId", tenant, "source", title, "docType", docType)));
        EmbeddingStoreIngestor.builder()
                .documentSplitter(DocumentSplitters.recursive(1200, 200))
                .embeddingModel(lc4jEmbeddings)
                .embeddingStore(lc4jStore)
                .build()
                .ingest(lcDoc);

        jdbc.update("""
                INSERT INTO knowledge_document (id, tenant_id, title, doc_type, chunking, chunk_count, checksum)
                VALUES (?, ?, ?, ?, ?, ?, ?)""", UUID.randomUUID(), tenant, title, docType, strategy.name(), docs.size(), checksum);
        return new IngestionReport(title, strategy.name(), docs.size(), false);
    }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList("SELECT title, doc_type, chunking, chunk_count, ingested_at FROM knowledge_document "
                + "WHERE tenant_id = ? ORDER BY ingested_at DESC", TenantContext.current());
    }

    private static Map<String, Object> metadata(String tenant, String title, String docType, Chunk c) {
        var m = new java.util.HashMap<String, Object>();
        m.put("tenantId", tenant);
        m.put("source", title);
        m.put("docType", docType);
        m.put("chunkIndex", c.index());
        if (c.section() != null) m.put("section", c.section());
        return m;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
