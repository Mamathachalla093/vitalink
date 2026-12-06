package com.vitalink.copilot.engine;

import com.vitalink.config.LangChain4jConfig.ClinicalAssistant;
import com.vitalink.copilot.CopilotAnswer;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.ContentMetadata;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** RAG pipeline #2 — LangChain4j AiServices with EmbeddingStoreContentRetriever + @Tool calling. */
@Component
public class LangChain4jCopilot implements CopilotEngine {
    private final ClinicalAssistant assistant;

    public LangChain4jCopilot(ClinicalAssistant assistant) { this.assistant = assistant; }

    public String name() { return "langchain4j"; }

    public CopilotAnswer ask(String question, UUID patientId) {
        String prompt = patientId == null ? question
                : question + "\n\nPatient in scope (call recentVitals with this id if relevant): " + patientId;
        var result = assistant.answer(prompt);
        var citations = result.sources().stream().map(LangChain4jCopilot::toCitation).toList();
        return new CopilotAnswer(result.content(), name(), citations, 0, 0);
    }

    private static CopilotAnswer.Citation toCitation(Content c) {
        var seg = c.textSegment();
        Object score = c.metadata().get(ContentMetadata.SCORE);
        String text = seg.text();
        return new CopilotAnswer.Citation(
                seg.metadata().getString("source") == null ? "unknown" : seg.metadata().getString("source"),
                seg.metadata().getString("section"),
                score instanceof Number n ? n.doubleValue() : 0.0,
                text.length() > 240 ? text.substring(0, 240) + "…" : text);
    }
}
