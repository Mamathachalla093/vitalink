package com.vitalink.shared;

import java.util.Optional;

/**
 * Carries the current tenant (health system / clinic) for multi-tenant SaaS isolation.
 * Populated from the JWT "tenant" claim by {@link com.vitalink.config.TenantFilter};
 * Kafka consumers set it explicitly from the event payload.
 */
public final class TenantContext {
    public static final String DEFAULT_TENANT = "demo-health";
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(String tenantId) { CURRENT.set(tenantId); }

    public static String current() {
        return Optional.ofNullable(CURRENT.get()).orElse(DEFAULT_TENANT);
    }

    /** Raw value without the default — used for context propagation. */
    public static String currentOrNull() { return CURRENT.get(); }

    public static void clear() { CURRENT.remove(); }

    /** Runs a block of work as the given tenant and always restores the previous value. */
    public static <T> T callAs(String tenantId, java.util.function.Supplier<T> work) {
        String previous = CURRENT.get();
        CURRENT.set(tenantId);
        try {
            return work.get();
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
}
