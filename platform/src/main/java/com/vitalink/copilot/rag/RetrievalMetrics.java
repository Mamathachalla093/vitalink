package com.vitalink.copilot.rag;

import java.util.List;
import java.util.Set;

/** Offline retrieval-quality metrics used by the evaluation harness (and CI quality gate). */
public final class RetrievalMetrics {
    private RetrievalMetrics() {}

    /** Fraction of relevant items found in the top-k results. */
    public static double recallAtK(List<String> retrieved, Set<String> relevant, int k) {
        if (relevant.isEmpty()) return 1.0;
        long hits = retrieved.stream().limit(k).filter(relevant::contains).count();
        return (double) hits / relevant.size();
    }

    /** 1 / rank of the first relevant item (0 if none). Averaged over queries this is MRR. */
    public static double reciprocalRank(List<String> retrieved, Set<String> relevant) {
        for (int i = 0; i < retrieved.size(); i++) if (relevant.contains(retrieved.get(i))) return 1.0 / (i + 1);
        return 0.0;
    }
}
