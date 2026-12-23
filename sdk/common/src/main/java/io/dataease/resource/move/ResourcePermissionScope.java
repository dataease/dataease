package io.dataease.resource.move;

import java.util.function.Supplier;

/** Signals authoritative permission reads. Carries no identity or privileges. */
public final class ResourcePermissionScope {
    private static final ThreadLocal<Boolean> FRESH = new ThreadLocal<>();

    private ResourcePermissionScope() {
    }

    public static boolean active() {
        return Boolean.TRUE.equals(FRESH.get());
    }

    public static <T> T fresh(Supplier<T> action) {
        if (active()) return action.get();
        FRESH.set(true);
        try {
            return action.get();
        } finally {
            FRESH.remove();
        }
    }
}
