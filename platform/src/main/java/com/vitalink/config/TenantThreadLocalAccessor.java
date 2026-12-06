package com.vitalink.config;

import com.vitalink.shared.TenantContext;
import io.micrometer.context.ContextRegistry;
import io.micrometer.context.ThreadLocalAccessor;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

/**
 * Propagates the tenant ThreadLocal across thread hops (GraphQL async data fetchers,
 * DataLoader batches, Reactor) using Micrometer context-propagation — the same mechanism
 * Spring uses for the SecurityContext and tracing.
 */
@Configuration
public class TenantThreadLocalAccessor implements ThreadLocalAccessor<String> {
    public static final String KEY = "vitalink.tenant";

    @PostConstruct
    void register() { ContextRegistry.getInstance().registerThreadLocalAccessor(this); }

    @Override public Object key() { return KEY; }
    @Override public String getValue() { return TenantContext.currentOrNull(); }
    @Override public void setValue(String value) { TenantContext.set(value); }
    @Override public void setValue() { TenantContext.clear(); }
}
