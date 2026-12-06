package com.vitalink.config;

import com.vitalink.copilot.ClinicalPrompts;
import com.vitalink.copilot.CopilotProperties;
import com.vitalink.copilot.PatientContextTools;
import com.vitalink.shared.TenantContext;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.time.Duration;

import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * LangChain4j wiring (RAG pipeline #2). Uses its own pgvector table so the two pipelines can
 * be evaluated side by side on the same corpus with different chunking (recursive splitter).
 */
@Configuration
public class LangChain4jConfig {

    /** Declarative AI service: LangChain4j generates the implementation (retrieval + tools + memory-less chat). */
    public interface ClinicalAssistant {
        @SystemMessage(ClinicalPrompts.SYSTEM)
        Result<String> answer(@UserMessage String question);
    }

    @Bean
    ChatModel lc4jChatModel(@Value("${spring.ai.ollama.base-url}") String baseUrl,
                            @Value("${spring.ai.ollama.chat.options.model}") String model) {
        return OllamaChatModel.builder().baseUrl(baseUrl).modelName(model).temperature(0.1)
                .timeout(Duration.ofSeconds(120)).build();
    }

    @Bean
    EmbeddingModel lc4jEmbeddingModel(@Value("${spring.ai.ollama.base-url}") String baseUrl,
                                      @Value("${spring.ai.ollama.embedding.options.model}") String model) {
        return OllamaEmbeddingModel.builder().baseUrl(baseUrl).modelName(model).timeout(Duration.ofSeconds(60)).build();
    }

    @Bean
    EmbeddingStore<TextSegment> lc4jEmbeddingStore(DataSource dataSource) {
        return PgVectorEmbeddingStore.datasourceBuilder()
                .datasource(dataSource)
                .table("lc4j_embeddings")
                .dimension(768)
                .createTable(true)
                .useIndex(true)
                .indexListSize(100)
                .build();
    }

    @Bean
    ContentRetriever lc4jContentRetriever(EmbeddingStore<TextSegment> store, EmbeddingModel embeddingModel,
                                          CopilotProperties props) {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store)
                .embeddingModel(embeddingModel)
                .maxResults(props.topK())
                .minScore(props.similarityThreshold())
                .dynamicFilter(query -> metadataKey("tenantId").isEqualTo(TenantContext.current()))
                .build();
    }

    @Bean
    ClinicalAssistant clinicalAssistant(ChatModel lc4jChatModel, ContentRetriever retriever, PatientContextTools tools) {
        return AiServices.builder(ClinicalAssistant.class)
                .chatModel(lc4jChatModel)
                .contentRetriever(retriever)
                .tools(tools)
                .build();
    }
}
