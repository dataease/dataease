package io.dataease.resource.move;

public interface ResourceMoveGuard {
    void lock();
    /** Advance the authorization revision once in the current transaction, which must already hold the lock. */
    void markChanged();

    /** Conservative write admission for operations that may change authorization or resource metadata. */
    default void lockForChange() {
        lock();
        markChanged();
    }
    long version();

    /** True only after this transaction has acquired the structure write lock. */
    default boolean held() {
        return false;
    }
}
