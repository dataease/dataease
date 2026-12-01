package io.dataease.datasource.strategy;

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

    public void record(Cleanup cleanup) {
        created.push(Objects.requireNonNull(cleanup));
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
