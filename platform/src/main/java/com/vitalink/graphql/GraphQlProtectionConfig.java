package com.vitalink.graphql;

import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * GraphQL lets clients ask for anything — including a deeply nested or enormous query that
 * takes the database down. Depth and complexity limits reject abusive queries before execution.
 */
@Configuration
public class GraphQlProtectionConfig {
    @Bean MaxQueryDepthInstrumentation maxQueryDepth() { return new MaxQueryDepthInstrumentation(10); }
    @Bean MaxQueryComplexityInstrumentation maxQueryComplexity() { return new MaxQueryComplexityInstrumentation(1000); }
}
