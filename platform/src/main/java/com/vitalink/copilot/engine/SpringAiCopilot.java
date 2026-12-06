package com.vitalink.copilot.engine;

import com.vitalink.copilot.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/** RAG pipeline #1 — Spring AI ChatClient + pgvector + hybrid retrieval + LLM rerank + tool calling. */
@Component
public class SpringAiCopilot implements CopilotEngine {
    private final ChatClient chat;
    private final HybridRetriever retriever;
    private final LlmReranker reranker;
    private final PatientContextTools tools;
    private final CopilotProperties props;

    public SpringAiCopilot(ChatClient.Builder builder, HybridRetriever retriever, LlmReranker reranker,
                           PatientContextTools tools, CopilotProperties props) {
        this.chat = builder.defaultSystem(ClinicalPrompts.SYSTEM).build();
        this.retriever = retriever;
        this.reranker = reranker;
        this.tools = tools;
        this.props = props;
    }

    public String name() { return "spring-ai"; }

    public CopilotAnswer ask(String question, UUID patientId) {
        List<RetrievedChunk> candidates = retriever.retrieve(question);
        List<RetrievedChunk> context = props.rerank()
                ? reranker.rerank(question, candidates, props.topK())
                : candidates.subList(0, Math.min(props.topK(), candidates.size()));

        StringBuilder ctx = new StringBuilder();
        IntStream.range(0, context.size()).forEach(i -> ctx.append("[%d] (source: %s%s)%n%s%n%n".formatted(i + 1,
                context.get(i).source(), context.get(i).section() == null ? "" : " — " + context.get(i).section(),
                context.get(i).text())));

        String user = """
                Context:
                %s
                %s
                Question: %s
                """.formatted(ctx.isEmpty() ? "(no matching knowledge base passages)" : ctx,
                patientId == null ? "" : "Patient in scope (call recentVitals with this id if relevant): " + patientId,
                question);

        var request = chat.prompt().user(user);
        if (patientId != null) request = request.tools(tools);
        String answer = request.call().content();
        return new CopilotAnswer(answer, name(), context.stream().map(RetrievedChunk::toCitation).toList(), 0, 0);
    }
}
