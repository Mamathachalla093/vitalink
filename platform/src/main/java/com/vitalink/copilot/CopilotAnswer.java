package com.vitalink.copilot;

import java.util.List;

public record CopilotAnswer(String answer, String engine, List<Citation> citations, int latencyMs, int redactionsApplied) {

    public record Citation(String source, String section, double score, String snippet) {}

    public CopilotAnswer withTiming(int latencyMs, int redactions) {
        return new CopilotAnswer(answer, engine, citations, latencyMs, redactions);
    }
}
