package com.vitalink.copilot;

import com.vitalink.copilot.rag.ReciprocalRankFusion;
import com.vitalink.shared.TenantContext;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Hybrid retrieval = dense vector search (pgvector HNSW, cosine) + lexical full-text search
 * (Postgres tsvector) fused with Reciprocal Rank Fusion. Both run in the same Postgres, so
 * there is no extra search cluster to operate — and both are filtered by tenant.
 */
@Component
public class HybridRetriever {
    private final VectorStore vectorStore;
    private final JdbcTemplate jdbc;
    private final CopilotProperties props;

    public HybridRetriever(VectorStore vectorStore, JdbcTemplate jdbc, CopilotProperties props) {
        this.vectorStore = vectorStore;
        this.jdbc = jdbc;
        this.props = props;
    }

    public record Trace(List<RetrievedChunk> dense, List<RetrievedChunk> lexical, List<RetrievedChunk> fused) {}

    public List<RetrievedChunk> retrieve(String query) { return trace(query).fused(); }

    public Trace trace(String query) {
        String tenant = TenantContext.current();
        List<RetrievedChunk> dense = vectorStore.similaritySearch(SearchRequest.builder()
                        .query(query)
                        .topK(props.candidateK())
                        .similarityThreshold(props.similarityThreshold())
                        .filterExpression("tenantId == '" + tenant.replace("'", "") + "'")
                        .build())
                .stream().map(HybridRetriever::fromDocument).toList();

        List<RetrievedChunk> lexical = jdbc.query("""
                SELECT id::text, content, metadata->>'source' AS source, metadata->>'section' AS section,
                       ts_rank_cd(content_tsv, websearch_to_tsquery('english', ?)) AS rank
                FROM vector_store
                WHERE metadata->>'tenantId' = ? AND content_tsv @@ websearch_to_tsquery('english', ?)
                ORDER BY rank DESC LIMIT ?
                """, (rs, i) -> new RetrievedChunk(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getDouble(5)),
                query, tenant, query, props.candidateK());

        Map<String, RetrievedChunk> byId = new LinkedHashMap<>();
        dense.forEach(c -> byId.putIfAbsent(c.id(), c));
        lexical.forEach(c -> byId.putIfAbsent(c.id(), c));
        List<RetrievedChunk> fused = ReciprocalRankFusion.fuse(
                        List.of(dense.stream().map(RetrievedChunk::id).toList(),
                                lexical.stream().map(RetrievedChunk::id).toList()),
                        ReciprocalRankFusion.DEFAULT_K)
                .stream()
                .map(e -> {
                    RetrievedChunk c = byId.get(e.getKey());
                    return new RetrievedChunk(c.id(), c.text(), c.source(), c.section(), e.getValue());
                })
                .toList();
        return new Trace(dense, lexical, fused);
    }

    private static RetrievedChunk fromDocument(Document d) {
        Map<String, Object> m = d.getMetadata();
        return new RetrievedChunk(d.getId(), d.getText(), String.valueOf(m.getOrDefault("source", "unknown")),
                (String) m.get("section"), d.getScore() == null ? 0 : d.getScore());
    }
}
