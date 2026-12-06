package com.vitalink.copilot;

import com.vitalink.copilot.engine.CopilotEngine;
import com.vitalink.copilot.rag.PhiRedactor;
import com.vitalink.shared.AuditEntry;
import com.vitalink.shared.AuditRepository;
import com.vitalink.shared.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Entry point for the copilot: guardrails (PHI redaction), engine routing, metrics, AI-usage audit. */
@Service
public class CopilotService {
    private final Map<String, CopilotEngine> engines;
    private final CopilotProperties props;
    private final MeterRegistry metrics;
    private final AuditRepository audit;
    private final RateLimiter rateLimiter;

    public CopilotService(List<CopilotEngine> engines, CopilotProperties props, MeterRegistry metrics, AuditRepository audit,
                          RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
        this.engines = engines.stream().collect(Collectors.toMap(CopilotEngine::name, Function.identity()));
        this.props = props;
        this.metrics = metrics;
        this.audit = audit;
    }

    public CopilotAnswer ask(String question, UUID patientId, String engineName) {
        String engineKey = engineName == null ? props.engine() : engineName.toLowerCase().replace('_', '-');
        CopilotEngine engine = engines.get(engineKey);
        if (engine == null) throw new IllegalArgumentException("Unknown copilot engine " + engineName);

        var principal = SecurityContextHolder.getContext().getAuthentication();
        rateLimiter.acquire(TenantContext.current() + ":" + (principal == null ? "anonymous" : principal.getName()));

        var redacted = props.redactPhi() ? PhiRedactor.redact(question) : new PhiRedactor.Result(question, 0);
        Timer.Sample sample = Timer.start(metrics);
        CopilotAnswer answer = engine.ask(redacted.text(), patientId);
        long nanos = sample.stop(metrics.timer("vitalink.copilot.latency", "engine", engine.name()));
        metrics.counter("vitalink.copilot.citations", "engine", engine.name()).increment(answer.citations().size());

        var auth = SecurityContextHolder.getContext().getAuthentication();
        audit.save(AuditEntry.of(TenantContext.current(), auth == null ? "anonymous" : auth.getName(), "AI_QUERY",
                "Copilot", patientId == null ? "-" : patientId.toString(),
                Map.of("engine", engine.name(), "question", redacted.text(), "citations", answer.citations().size())));
        return answer.withTiming((int) (nanos / 1_000_000), redacted.redactions());
    }
}
