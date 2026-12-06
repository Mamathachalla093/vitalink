package com.vitalink.copilot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Second-stage reranker: the LLM reads the query against each fused candidate and returns a
 * relevance ordering (listwise reranking). Retrieval casts a wide net (candidate-k ≈ 20),
 * reranking keeps the precise top-k (≈ 6) that fit the context window. Degrades gracefully
 * to the fused order if the model output is malformed. A cross-encoder (e.g. bge-reranker)
 * can replace this behind the same method.
 */
@Component
public class LlmReranker {
    private static final Logger log = LoggerFactory.getLogger(LlmReranker.class);
    private final ChatClient chat;

    public LlmReranker(ChatClient.Builder builder) { this.chat = builder.build(); }

    public record Ranking(List<Integer> mostRelevantFirst) {}

    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates, int topK) {
        if (candidates.size() <= 1) return candidates;
        StringBuilder passages = new StringBuilder();
        IntStream.range(0, candidates.size()).forEach(i -> passages.append("[%d] %s%n%n".formatted(i,
                candidates.get(i).text().length() > 700 ? candidates.get(i).text().substring(0, 700) : candidates.get(i).text())));
        try {
            Ranking ranking = chat.prompt()
                    .system("You rank passages by how directly they answer the question. Return only passage indices, most relevant first. Omit irrelevant passages.")
                    .user("Question: " + query + "\n\nPassages:\n" + passages)
                    .call()
                    .entity(Ranking.class);
            List<RetrievedChunk> out = new ArrayList<>();
            for (Integer i : new LinkedHashSet<>(ranking.mostRelevantFirst())) {
                if (i != null && i >= 0 && i < candidates.size()) out.add(candidates.get(i));
                if (out.size() == topK) break;
            }
            return out.isEmpty() ? candidates.subList(0, Math.min(topK, candidates.size())) : out;
        } catch (RuntimeException e) {
            log.warn("Rerank failed, falling back to fused order: {}", e.getMessage());
            return candidates.subList(0, Math.min(topK, candidates.size()));
        }
    }
}
