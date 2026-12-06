package com.vitalink.copilot;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vitalink.copilot.rag.RetrievalMetrics;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Offline evaluation harness over a golden question set: compares dense-only, lexical-only
 * and hybrid (RRF) retrieval on recall@k and MRR. Runs in CI as a quality gate so a change to
 * chunking or embeddings can't silently degrade answers.
 */
@Service
public class RagEvaluationService {
    private final HybridRetriever retriever;
    private final ObjectMapper mapper;

    public RagEvaluationService(HybridRetriever retriever, ObjectMapper mapper) {
        this.retriever = retriever;
        this.mapper = mapper;
    }

    public record GoldenQuestion(String question, Set<String> relevantSources) {}
    public record ModeScore(String mode, double recallAt5, double mrr) {}
    public record EvalReport(int questions, List<ModeScore> scores) {}

    public EvalReport run() throws IOException {
        List<GoldenQuestion> golden = mapper.readValue(new ClassPathResource("knowledge/eval-set.json").getInputStream(),
                new TypeReference<>() {});
        double[] recall = new double[3], mrr = new double[3];
        for (GoldenQuestion q : golden) {
            var trace = retriever.trace(q.question());
            List<List<RetrievedChunk>> modes = List.of(trace.dense(), trace.lexical(), trace.fused());
            for (int m = 0; m < 3; m++) {
                List<String> sources = List.copyOf(new LinkedHashSet<>(modes.get(m).stream().map(RetrievedChunk::source).toList()));
                recall[m] += RetrievalMetrics.recallAtK(sources, q.relevantSources(), 5);
                mrr[m] += RetrievalMetrics.reciprocalRank(sources, q.relevantSources());
            }
        }
        int n = Math.max(1, golden.size());
        String[] names = {"dense", "lexical", "hybrid-rrf"};
        List<ModeScore> scores = new java.util.ArrayList<>();
        for (int m = 0; m < 3; m++) scores.add(new ModeScore(names[m], recall[m] / n, mrr[m] / n));
        return new EvalReport(golden.size(), scores);
    }
}
