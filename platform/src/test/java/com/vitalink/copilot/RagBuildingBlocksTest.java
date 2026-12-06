package com.vitalink.copilot;

import com.vitalink.copilot.rag.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RagBuildingBlocksTest {

    @Test
    void sectionAwareChunkingKeepsHeadingPathAndNeverMixesSections() {
        String doc = """
                # Device IFU
                ## Alarms
                ### E-07 Bluetooth failure
                Move within 3 metres of the hub.
                ### E-03 Weak signal
                Warm the hand.
                """;
        List<Chunk> chunks = new ChunkingStrategy.SectionAware(1200, 200).split(doc);
        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).section()).isEqualTo("Device IFU > Alarms > E-07 Bluetooth failure");
        assertThat(chunks.get(0).text()).contains("3 metres").doesNotContain("Warm the hand");
        assertThat(chunks.get(1).section()).endsWith("E-03 Weak signal");
    }

    @Test
    void fixedWindowRespectsSizeAndOverlaps() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 200; i++) sb.append("Sentence number ").append(i).append(" is here. ");
        List<Chunk> chunks = new ChunkingStrategy.FixedWindow(300, 60).split(sb.toString());
        assertThat(chunks).hasSizeGreaterThan(10);
        assertThat(chunks).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(300));
        // consecutive chunks overlap: the start of chunk n+1 is contained in chunk n
        for (int i = 0; i + 1 < chunks.size(); i++) {
            assertThat(chunks.get(i).text()).contains(chunks.get(i + 1).text().substring(0, 15));
        }
    }

    @Test
    void reciprocalRankFusionRewardsAgreementBetweenRetrievers() {
        var fused = ReciprocalRankFusion.fuse(List.of(List.of("a", "b", "c"), List.of("c", "d", "a")), 60);
        assertThat(fused.get(0).getKey()).isIn("a", "c");
        assertThat(fused.stream().map(e -> e.getKey()).toList()).containsExactlyInAnyOrder("a", "b", "c", "d");
        assertThat(fused.getLast().getKey()).isIn("b", "d");
    }

    @Test
    void phiRedactorRemovesIdentifiers() {
        var r = PhiRedactor.redact("Pt MRN: AB-12345, DOB 04/12/1951, call 555-123-4567 or jo@example.com, SSN 123-45-6789");
        assertThat(r.text()).doesNotContain("AB-12345", "04/12/1951", "555-123-4567", "jo@example.com", "123-45-6789");
        assertThat(r.redactions()).isEqualTo(5);
    }

    @Test
    void retrievalMetrics() {
        assertThat(RetrievalMetrics.recallAtK(List.of("x", "a", "b"), Set.of("a", "b"), 2)).isEqualTo(0.5);
        assertThat(RetrievalMetrics.reciprocalRank(List.of("x", "a"), Set.of("a"))).isEqualTo(0.5);
    }
}
