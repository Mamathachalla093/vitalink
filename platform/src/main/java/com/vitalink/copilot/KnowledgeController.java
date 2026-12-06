package com.vitalink.copilot;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** REST API used by the React knowledge-ops console (ingestion, retrieval debugging, evaluation). */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {
    private final KnowledgeIngestionService ingestion;
    private final HybridRetriever retriever;
    private final LlmReranker reranker;
    private final RagEvaluationService evaluation;
    private final CopilotProperties props;

    public KnowledgeController(KnowledgeIngestionService ingestion, HybridRetriever retriever, LlmReranker reranker,
                               RagEvaluationService evaluation, CopilotProperties props) {
        this.ingestion = ingestion;
        this.retriever = retriever;
        this.reranker = reranker;
        this.evaluation = evaluation;
        this.props = props;
    }

    @GetMapping
    public List<Map<String, Object>> documents() { return ingestion.list(); }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public KnowledgeIngestionService.IngestionReport upload(@RequestPart("file") MultipartFile file,
                                                            @RequestParam String docType,
                                                            @RequestParam(defaultValue = "SECTION_AWARE") String chunking) throws IOException {
        String title = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        return ingestion.ingest(file.getResource(), title, docType, chunking);
    }

    public record SearchRequest(String query) {}
    public record SearchTrace(List<RetrievedChunk> dense, List<RetrievedChunk> lexical,
                              List<RetrievedChunk> fused, List<RetrievedChunk> reranked) {}

    @PostMapping("/search")
    public SearchTrace search(@RequestBody SearchRequest request) {
        var trace = retriever.trace(request.query());
        return new SearchTrace(trace.dense(), trace.lexical(), trace.fused(),
                reranker.rerank(request.query(), trace.fused(), props.topK()));
    }

    @PostMapping("/evaluate")
    public RagEvaluationService.EvalReport evaluate() throws IOException { return evaluation.run(); }
}
