package com.vitalink.copilot.rag;

import java.util.*;

/**
 * Reciprocal Rank Fusion (Cormack et al., 2009): score(d) = Σ 1 / (k + rank_i(d)).
 * Fuses dense (semantic) and lexical (keyword) rankings without having to calibrate their
 * raw scores against each other. Lexical search rescues exact terms that embeddings blur —
 * error codes ("E-07"), LOINC codes, drug names, device model numbers.
 */
public final class ReciprocalRankFusion {
    public static final int DEFAULT_K = 60;

    private ReciprocalRankFusion() {}

    public static List<Map.Entry<String, Double>> fuse(List<List<String>> rankings, int k) {
        Map<String, Double> scores = new LinkedHashMap<>();
        for (List<String> ranking : rankings) {
            for (int rank = 0; rank < ranking.size(); rank++) {
                scores.merge(ranking.get(rank), 1.0 / (k + rank + 1), Double::sum);
            }
        }
        List<Map.Entry<String, Double>> fused = new ArrayList<>(scores.entrySet());
        fused.sort(Map.Entry.<String, Double>comparingByValue().reversed());
        return fused;
    }
}
