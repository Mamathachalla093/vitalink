package com.vitalink.copilot;

public record RetrievedChunk(String id, String text, String source, String section, double score) {
    public CopilotAnswer.Citation toCitation() {
        String snippet = text.length() > 240 ? text.substring(0, 240) + "…" : text;
        return new CopilotAnswer.Citation(source, section, score, snippet);
    }
}
