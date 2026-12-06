package com.vitalink.graphql;

import org.springframework.graphql.server.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * Authenticates graphql-ws subscriptions: browsers can't set headers on a WebSocket, so the
 * client sends {"Authorization": "Bearer …"} in connection_init; we validate it with the same
 * JwtDecoder as HTTP and pin the tenant to the socket session.
 */
@Component
public class WebSocketTenantInterceptor implements WebSocketGraphQlInterceptor {
    static final String TENANT = "tenant";
    private final JwtDecoder decoder;

    public WebSocketTenantInterceptor(JwtDecoder decoder) { this.decoder = decoder; }

    @Override
    public Mono<Object> handleConnectionInitialization(WebSocketSessionInfo info, Map<String, Object> payload) {
        Object header = payload.get("Authorization");
        if (!(header instanceof String s) || !s.startsWith("Bearer ")) {
            return Mono.error(new IllegalStateException("Missing bearer token in connection_init"));
        }
        Jwt jwt = decoder.decode(s.substring(7));
        info.getAttributes().put(TENANT, jwt.getClaimAsString(TENANT));
        return Mono.empty();
    }

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        if (request instanceof WebSocketGraphQlRequest ws) {
            Object tenant = ws.getSessionInfo().getAttributes().get(TENANT);
            if (tenant != null) {
                request.configureExecutionInput((input, builder) ->
                        builder.graphQLContext(Map.of(TENANT, tenant)).build());
            }
        }
        return chain.next(request);
    }
}
