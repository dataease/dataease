package io.dataease.resource.move;

import java.util.function.Supplier;

public interface ResourcePermissionRead {
    /**
     * Evaluate one complete, side-effect-free authorization decision using authoritative permission reads.
     * Does not reject ordinary reads on global resource revision changes.
     */
    <T> T consistent(Supplier<T> decision);

    /** Compatibility entry point for callers that allow replay; implementations need not retry. */
    default <T> T replayable(Supplier<T> decision) {
        return consistent(decision);
    }
}
