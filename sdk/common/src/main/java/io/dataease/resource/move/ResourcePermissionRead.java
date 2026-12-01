package io.dataease.resource.move;

import java.util.function.Supplier;

public interface ResourcePermissionRead {
    /** Evaluate one complete, side-effect-free authorization decision. */
    <T> T consistent(Supplier<T> decision);

    /** The caller guarantees fixed inputs and that the entire decision may be evaluated twice. */
    default <T> T replayable(Supplier<T> decision) {
        return consistent(decision);
    }
}
