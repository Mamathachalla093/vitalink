package com.vitalink.copilot;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("vitalink.copilot")
public record CopilotProperties(String engine, int topK, int candidateK, double similarityThreshold,
                                boolean rerank, boolean redactPhi) {}
