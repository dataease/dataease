package io.dataease.ai.engine.conversation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.datasource.provider.DatasourceExecutionVersion;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import io.dataease.api.ai.conversation.AiConversationDtos;

/** 业务上下文与权限边界。共享引擎不解析或执行 SQL，不持有数据源凭据。 */
public interface AiConversationScene {
    /** A recoverable structured-answer error. The message must contain only model-visible diagnostics. */
    final class InvalidAnswer extends RuntimeException {
        /** Kept server-side. Never derive recovery options from model or diagnostic text. */
        public enum Alternative { NONE, CALCULATED_FIELD, REMOVE_FIXED_SELECTOR }

        private final Alternative alternative;

        public InvalidAnswer(String diagnostic) { this(diagnostic, Alternative.NONE); }

        public InvalidAnswer(String diagnostic, Alternative alternative) {
            super(diagnostic);
            this.alternative = alternative;
        }

        public Alternative alternative() { return alternative; }
    }
    record Resource(String id, String name) { }
    /** Trusted scene declaration after current business authorization and canonical metadata resolution. */
    record ResourceClaim(String datasourceId, String table, String operation) { }
    default List<ResourceClaim> resourceClaims(Context context) { return List.of(); }
    record ResourceRevision(String id, String revision, boolean isCross) {}
    /** In-memory editor state. */
    interface SceneState { }
    record Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables,
                   boolean isCross, ResourceRevision editorResource, @JsonIgnore SceneState sceneState,
                   @JsonInclude(JsonInclude.Include.NON_NULL) DatasourceExecutionVersion executionVersion,
                   @JsonIgnore String sqlBasis) {
        public Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables,
                       boolean isCross, ResourceRevision editorResource, SceneState sceneState, DatasourceExecutionVersion executionVersion) {
            this(resourceId, resourceName, revision, instruction, selectedTables, isCross, editorResource, sceneState, executionVersion, null);
        }
        public Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables,
                       boolean isCross, ResourceRevision editorResource, SceneState sceneState) {
            this(resourceId, resourceName, revision, instruction, selectedTables, isCross, editorResource, sceneState, null);
        }
        public Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables, boolean isCross, ResourceRevision editorResource) {
            this(resourceId, resourceName, revision, instruction, selectedTables, isCross, editorResource, null);
        }
        public Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables, boolean isCross) {
            this(resourceId, resourceName, revision, instruction, selectedTables, isCross, null);
        }
        public Context(String resourceId, String resourceName, String revision, String instruction, List<String> selectedTables) {
            this(resourceId, resourceName, revision, instruction, selectedTables, false);
        }
        public Context(String resourceId, String resourceName, String revision, String instruction) {
            this(resourceId, resourceName, revision, instruction, null);
        }
    }
    default Context resolve(AiConversationDtos.Open editor) {
        if (editor.preview() != null) throw AiErrors.error("invalid");
        return resolve(java.util.Objects.toString(editor.resourceId(), ""), java.util.Objects.toString(editor.sql(), ""));
    }
    default Context resolveTask(String resourceId, String input, List<String> selectedTables) {
        if (selectedTables != null && !selectedTables.isEmpty()) throw AiErrors.unsupported("scope_mismatch");
        return resolve(resourceId, input);
    }
    default List<AiToolProtocol.Definition> tools() { return List.of(); }
    default List<AiToolProtocol.Definition> tools(Context context) { return tools(); }
    /** Approved facts frozen with the question and retained with the corresponding answer. */
    record TurnFacts(Map<String, Object> prompt, Map<String, Object> history) {
        public static final TurnFacts EMPTY = new TurnFacts(Map.of(), Map.of());
    }
    default TurnFacts turnFacts(Context context) { return TurnFacts.EMPTY; }
    default int maxCallsPerReply() { return 1; }
    /** Classify a multi-call reply before execution. Scenes may reject incompatible tools in the batch. */
    default boolean usesProposalAlternatives(List<AiToolProtocol.Call> calls) { return false; }
    /** Lower values execute first when a model groups independent reads in the same reply. */
    default int toolBatchOrder(String tool) { return 0; }
    /** Only the validated result of a structured answer is visible to the editor. */
    default boolean structuredAnswer() { return false; }
    default String question(Context context, String text) { return text; }
    default boolean continues(Context previous, Context next) { return true; }
    default boolean retainsDialogue(Context previous, Context next) { return true; }
    /** A formal editor presents and retains each answer and its author-visible process. */
    default boolean editorConversation() { return false; }

    /** Shared model instructions are selected by the business scene, independently of session and audit behavior. */
    enum SharedPrompt {
        DATASET_EDITOR("editor-shared.md"), VISUALIZATION("visualization-shared.md");

        final String text;
        SharedPrompt(String resource) { text = AiPromptResources.read(resource); }
    }
    default SharedPrompt sharedPrompt() { return null; }

    /** Hide provider call IDs, arguments and failed payloads from author-visible steps. */
    default boolean hideToolInputs() { return false; }
    /** Internal immutable snapshot. Parameters and raw results are never serialized into model history by default. */
    record HistoricalStep(int number, String callId, String name, String status, Map<String, String> parameters,
                          String result, String error) {
        public HistoricalStep { parameters = Map.copyOf(parameters); }
    }
    /** Field selection supplied by the history tool, independent of the editor's language. */
    record HistoricalFields(List<String> names, boolean temporal, boolean count, boolean listNames) {
        public HistoricalFields { names = List.copyOf(names); }
    }
    /** The original scope has just been reauthorized. Return only model-visible facts requested by the tool. */
    default Map<String, Object> historicalEvidence(Context original, HistoricalStep step, HistoricalFields fields) { return Map.of(); }
    /** The authored SQL/formula offered by a proposal tool, without internal application bindings. */
    default String proposedContent(String tool, Map<String, String> arguments) { return null; }
    /** Projection shared with the model and retained in its conversation history. */
    default String modelToolResult(String name, String result) { return result; }
    /** Author-visible projection, excluding any internal application bindings. */
    default String visibleToolResult(String name, String result) { return result; }
    default String visibleToolResult(String name, String result, Locale locale) { return visibleToolResult(name, result); }
    /** A failed business validation may be delivered as a reference-only suggestion. */
    default boolean retainToolFailure(String name, String result) { return false; }
    /** Safe terminal reason for an INVALID tool result after the correction budget is exhausted. */
    default String invalidToolResultCode(String name, String result) { return "invalid"; }
    default boolean applicable(AiConversationDtos.Result result) { return "SQL_SUGGESTION".equals(result.type()); }
    default void authorizeRetry(Context context) { }
    default void authorizeCopyTarget(String target, boolean isCross) { throw AiErrors.error("invalid"); }
    /** Trusted execution strategy; a task-only business cannot be invoked through foreground routes. */
    default boolean backgroundOnly() { return false; }
    default String capability() { return code() + ".assist"; }
    /** Pure business-result projection, reusable by execution lifecycles after their own authority check. */
    default AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools, String editorId, String draftVersion) {
        return new AiConversationDtos.Result("EXPLANATION", text, null, context.resourceId(), context.resourceName(), context.revision(), editorId, draftVersion);
    }
    /** Parameters were strictly validated; context is always the server-owned scope. */
    default String execute(Context context, String name, Map<String, String> arguments) {
        throw AiErrors.diagnostic("tool_configuration_invalid", "TOOL", null, "not_implemented");
    }
    default String execute(Context context, String name, Map<String, String> arguments, Runnable active, long deadline) {
        active.run();
        return execute(context, name, arguments);
    }
    @FunctionalInterface
    interface ToolExecution {
        String execute(String name, Map<String, String> arguments, Runnable active, long deadline);
    }
    default ToolExecution beginTurn(Context context) {
        return (name, arguments, active, deadline) -> execute(context, name, arguments, active, deadline);
    }
    /** Initialize tool scope with the author's current question. */
    default ToolExecution beginTurn(Context context, String question) {
        return beginTurn(context);
    }
    default ToolExecution beginTurn(Context context, String question, List<String> previousReadTables) {
        return beginTurn(context, question);
    }
    String code();
    List<Resource> resources();
    Context resolve(String resourceId, String input);
    /** 经过当前业务权限链复核操作、资源范围及版本；可在受控身份作用域内重复调用。 */
    void authorize(Context context);
}
