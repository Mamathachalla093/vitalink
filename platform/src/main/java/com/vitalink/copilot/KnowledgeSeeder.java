package com.vitalink.copilot;

import com.vitalink.shared.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Seeds the demo tenant's knowledge base with the bundled synthetic documents on first start. */
@Component
@ConditionalOnProperty(name = "vitalink.copilot.seed", havingValue = "true", matchIfMissing = true)
public class KnowledgeSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeeder.class);
    private final KnowledgeIngestionService ingestion;

    public KnowledgeSeeder(KnowledgeIngestionService ingestion) { this.ingestion = ingestion; }

    @Override
    public void run(ApplicationArguments args) {
        try {
            Resource[] docs = new PathMatchingResourcePatternResolver().getResources("classpath:knowledge/*.md");
            for (Resource doc : docs) {
                String name = doc.getFilename() == null ? "doc" : doc.getFilename().replace(".md", "");
                String type = name.startsWith("ifu-") ? "DEVICE_IFU" : name.startsWith("protocol-") ? "CARE_PROTOCOL" : "SOP";
                String text = doc.getContentAsString(StandardCharsets.UTF_8);
                var report = TenantContext.callAs(TenantContext.DEFAULT_TENANT,
                        () -> ingestion.ingestText(text, name, type, "SECTION_AWARE"));
                log.info("Knowledge seed {}: {} chunks{}", name, report.springAiChunks(), report.skippedDuplicate() ? " (already indexed)" : "");
            }
        } catch (Exception e) {
            // Keep the platform usable for core RPM flows even if the model server is not up yet.
            log.warn("Knowledge seeding skipped (is Ollama running with nomic-embed-text?): {}", e.getMessage());
        }
    }
}
