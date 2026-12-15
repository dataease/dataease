package io.dataease.datasource.strategy;

import io.dataease.utils.LogUtil;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/** Records only acknowledged creations in this request, in dependency order. */
public final class DatasourceCreateReceipt {
    @FunctionalInterface
    public interface Cleanup {
        void run() throws Exception;
    }

    private final Deque<Cleanup> created = new ArrayDeque<>();
    private final Deque<Runnable> afterCommit = new ArrayDeque<>();

    public void record(Cleanup cleanup) {
        created.push(Objects.requireNonNull(cleanup));
    }

    public void afterCommit(Runnable action) {
        afterCommit.push(Objects.requireNonNull(action));
    }

    public void commit() {
        while (!afterCommit.isEmpty()) {
            try {
                afterCommit.pop().run();
            } catch (Exception e) {
                LogUtil.error("Datasource creation post-commit action failed", e);
            }
        }
    }

    public void rollback() throws Exception {
        Exception failure = null;
        while (!created.isEmpty()) {
            try {
                created.pop().run();
            } catch (Exception e) {
                if (failure == null) failure = new Exception("Datasource creation cleanup failed");
                failure.addSuppressed(e);
            }
        }
        if (failure != null) throw failure;
    }
}
