package io.dataease.resource.move;

/** Coordinates resource structure and authorization writes in the same transaction. */
public interface ResourceMoveGuard {
    void lock();

    /** Compatibility alias for older callers; no global permission revision is maintained. */
    @Deprecated
    default void lockForChange() {
        lock();
    }

    /** Compatibility no-op for extensions compiled against the former revision protocol. */
    @Deprecated
    default void markChanged() {
    }

    /** Compatibility sentinel; this value must not be used to validate permissions. */
    @Deprecated
    default long version() {
        return 0L;
    }

    /** True only after this transaction has acquired the structure write lock. */
    default boolean held() {
        return false;
    }
}
