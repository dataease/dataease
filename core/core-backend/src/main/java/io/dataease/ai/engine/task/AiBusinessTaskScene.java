package io.dataease.ai.engine.task;

import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ds.DatasourceMetadataAiApi.MetadataResult;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** A durable business operation with model calls and short, fenced writes. */
public interface AiBusinessTaskScene extends AiConversationScene {
    @Override
    default boolean backgroundOnly() { return true; }

    @Override
    default List<Resource> resources() { return List.of(); }

    @Override
    default Context resolve(String resourceId, String input) { throw AiErrors.error("unsupported"); }

    void authorizeResource(String resourceId);

    ResourceClaim resourceClaim(String resourceId);

    @Override
    default List<ResourceClaim> resourceClaims(Context context) {
        return List.of(resourceClaim(context.resourceId()));
    }

    /** Facts known at acceptance before metadata I/O or the first item write. */
    default BatchProgress initialProgress(Context context) { return null; }

    void execute(Context context, Execution execution);

    interface BatchProgress {
        int written();
        MetadataResult metadata();
    }

    interface Execution {
        void check();
        default void preview(String summary, String text) {}
        default void tableProgress(java.util.List<io.dataease.api.ds.DatasourceMetadataAiApi.TableProgress> tables) {}
        default <T> T stream(Prompt prompt, java.util.function.Consumer<String> delta, Function<String, T> validate) {
            return call(prompt, validate);
        }
        /** Project the in-flight item if the deadline prevents its normal write. No business I/O here. */
        void onItemTimeout(Supplier<BatchProgress> summary);
        /** Called before continuing past a failed item in a batch. */
        void itemFailed(String item, RuntimeException cause);
        default String call(Prompt prompt) { return call(prompt, Function.identity()); }
        /** Validate the returned business payload within the scope of its model exchange. */
        <T> T call(Prompt prompt, Function<String, T> validate);
        /** Persist business changes and their cumulative summary in the same transaction. */
        <T> T write(Supplier<T> operation);
    }
}
