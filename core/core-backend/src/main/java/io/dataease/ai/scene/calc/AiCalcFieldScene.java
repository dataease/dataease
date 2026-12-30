package io.dataease.ai.scene.calc;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.dialect.DialectGuideTools;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPreviewFailure;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.ai.tool.datasource.SqlOutputFieldProof;
import io.dataease.api.ai.conversation.AiConversationDtos.*;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.dataset.manage.DatasetDataManage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class AiCalcFieldScene implements AiConversationScene {
    private static final String INSTRUCTION = AiPromptResources.read("editor-calc-field.md");
    private static final String REVALIDATE = "revalidate_current_formula";
    private static final AiToolProtocol.Definition CURRENT_FORMULA = AiTool.readOnly("tools/editor.md", REVALIDATE);
    private static final List<AiTool<AiQueryDialect.Dialect>> DIALECT_TOOLS = List.of(
            DialectGuideTools.list(dialect -> dialect), DialectGuideTools.read(dialect -> dialect));
    private static final String PROPOSE = "propose_calc_field";
    private static final AiToolProtocol.Definition TOOL = AiTool.readOnly("tools/editor.md", PROPOSE, "expression", "name", "groupType", "deType").asEditorProposal();
    private record Draft(long target, String dataset, List<ResourceRevision> sources, Map<Long, CalcFieldAccess.Column> columns,
                         CalcFieldAccess.Grant grant, Set<String> originalOutputs, AiQueryDialect.Dialect dialect,
                         String executionFingerprint, boolean preserveType, String currentExpression, boolean sqlPreviewUnavailable) implements SceneState { }

    private final io.dataease.ai.tool.sql.AiSqlStaticValidator sqlValidator = new io.dataease.ai.tool.sql.AiSqlStaticValidator();

    @jakarta.annotation.PreDestroy
    public void close() { sqlValidator.close(); }

    private final AiDatasourceTools metadata;
    private final AiQueryDialect dialects;
    private final DatasetSqlSemanticTools semanticTools;
    private final CalcFieldAccess access;
    private final DatasetDataManage preview;
    private final SqlOutputFieldProof sqlOutputProof;

    public AiCalcFieldScene(AiDatasourceTools metadata, CalcFieldAccess access, DatasetDataManage preview,
                            DatasetSqlSemanticTools semanticTools, AiQueryDialect dialects, SqlOutputFieldProof sqlOutputProof) {
        this.metadata = metadata;
        this.dialects = dialects;
        this.semanticTools = semanticTools;
        this.access = access;
        this.preview = preview;
        this.sqlOutputProof = sqlOutputProof;
    }

    @Override public String code() { return "dataset-calc-field"; }
    @Override public SharedPrompt sharedPrompt() { return SharedPrompt.DATASET_EDITOR; }
    @Override public List<Resource> resources() { return List.of(); }
    @Override public Context resolve(String resourceId, String input) { throw AiErrors.error("invalid"); }
    @Override public List<AiToolProtocol.Definition> tools() { return List.of(TOOL, CURRENT_FORMULA, DIALECT_TOOLS.getFirst().definition(), DIALECT_TOOLS.getLast().definition()); }
    @Override public int maxCallsPerReply() { return 4; }
    @Override public boolean usesProposalAlternatives(List<AiToolProtocol.Call> calls) {
        // Revalidation reports on the author's current draft and must run on its own.
        if (calls.stream().anyMatch(call -> REVALIDATE.equals(call.name())))
            throw AiErrors.diagnostic("tool_combination_invalid", "TOOL_VALIDATION", "delta.tool_calls", "revalidate_alone");
        return calls.stream().allMatch(call -> PROPOSE.equals(call.name()));
    }
    @Override public boolean editorConversation() { return true; }

    @Override public Context resolve(Open editor) {
        try {
            return prepareContext(editor);
        } catch (AiErrors.Failure failure) {
            // Metadata and the serialized draft are inputs until the conversation opens.
            if ("tool_result_limit".equals(failure.safeCode())) throw AiErrors.error("input_limit");
            throw failure;
        }
    }

    private Context prepareContext(Open editor) {
        var input = editor.calcField();
        if (input == null || input.dataset() == null || input.fieldId() == null || editor.preview() != null
                || editor.systemVariableNames() != null || editor.systemVariableIds() != null) throw AiErrors.error("invalid");
        if (editor.resourceId() == null || editor.resourceId().isBlank()) throw AiErrors.error("calc_canvas_manual");
        if (editor.isCross() == null || !Objects.equals(editor.isCross(), input.dataset().getIsCross()))
            throw AiErrors.unsupported("scope_mismatch");
        var resource = metadata.resolve(editor.resourceId());
        boolean isCross = editor.isCross();
        var execution = dialects.execution(resource.type(), isCross);
        var baseDialect = execution.base();
        if (!baseDialect.canGenerateDraft()) throw AiErrors.error("calc_dialect_manual");
        var draft = CalcFieldCanvas.copy(CalcFieldCanvas.json(input.dataset()));
        var canvas = new CalcFieldCanvas(metadata, resource, isCross, sqlValidator, baseDialect.adapter(), sqlOutputProof);
        var saved = access.authorizedDataset(draft);
        canvas.rebuild(draft, saved, input.sqlOutputEvidence());
        CalcFieldInputs.checkFieldList(draft.getAllFields(), canvas.physical);
        var grant = access.grant(draft, canvas.columns, input.fieldId(), saved);
        if (canvas.hasDraftSql && (!grant.hidden().isEmpty() || grant.rowRestricted())) throw AiErrors.error("calc_sql_manual");
        var originalOutputs = CalcFieldInputs.checkNodes(draft.getUnion().getFirst(), grant, resource.type());
        draft.getAllFields().forEach(canvas::restoreOutputType);
        var semantics = new CalcFieldSemantics(canvas, semanticTools);
        var fields = new CalcFieldInputs(draft, input.fieldId(), grant, canvas.columns, semantics);
        var tableMeanings = semantics.tables();
        var version = metadata.editorDatabaseVersion(resource, execution);
        var dialect = dialects.withVersion(execution, version);
        // This is the author-selected editor text, including unfinished input. Only tool candidates execute.
        String basis = Objects.toString(editor.sql(), "");
        var context = new LinkedHashMap<String, Object>(Map.of(
                "executionDialect", dialect.displayName(), "dialectReferenceAvailable", dialect.supported(), "fields", fields.projection,
                "tables", tableMeanings, "currentExpression", basis));
        String guidance = AiDatasourceTools.addEditorDatabaseVersion(context, execution.type(), version);
        String instruction = INSTRUCTION + guidance + "\n" + AiToolProtocol.result(context);
        String snapshot = CalcFieldCanvas.json(draft);
        // Bind every physical source revision. Discard the metadata caches after this open operation.
        var sources = canvas.sources.values().stream()
                .map(s -> new ResourceRevision(s.resourceId(), s.revision(), isCross)).toList();
        String executionFingerprint = execution.fingerprint(dialect);
        String revision = AiPromptFingerprint.of(new Prompt(snapshot + CalcFieldCanvas.json(fields.projection) + CalcFieldCanvas.json(tableMeanings)
                + CalcFieldCanvas.json(sources) + CalcFieldCanvas.json(originalOutputs) + executionFingerprint
                + grant.savedVersion() + input.fieldId() + canvas.sqlPreviewUnavailable));
        return new Context(resource.id(), resource.name(), revision, instruction, null, isCross, null,
                new Draft(input.fieldId(), snapshot, sources, Map.copyOf(canvas.columns), grant, Set.copyOf(originalOutputs),
                        dialect, executionFingerprint, Boolean.TRUE.equals(input.preserveType()),
                        Objects.toString(input.currentExpression(), basis), canvas.sqlPreviewUnavailable), version);
    }

    @Override public void authorize(Context context) {
        var scope = (Draft) context.sceneState();
        for (var source : scope.sources()) {
            var current = metadata.authorize(new AiDatasourceTools.Scope(source.id(), source.revision(), source.isCross()));
            if (source.id().equals(context.resourceId())) {
                var execution = dialects.execution(current.type(), source.isCross());
                var dialect = dialects.withVersion(execution, context.executionVersion());
                if (!scope.executionFingerprint().equals(execution.fingerprint(dialect)))
                    throw AiErrors.error("scope_changed");
            }
        }
        var grant = access.grant(CalcFieldCanvas.copy(scope.dataset()), scope.columns(), scope.target());
        if (!grant.equals(scope.grant())) throw AiErrors.error("scope_changed");
    }

    @Override public ToolExecution beginTurn(Context context) {
        var scope = (Draft) context.sceneState();
        return (name, args, active, deadline) -> {
            boolean current = REVALIDATE.equals(name);
            active.run();
            authorize(context);
            if (!current && !PROPOSE.equals(name))
                return AiTool.execute(DIALECT_TOOLS, scope.dialect(), name, args, active, deadline);
            var draft = CalcFieldCanvas.copy(scope.dataset());
            var fields = new CalcFieldInputs(draft, scope.target(), scope.grant(), scope.columns(), null);
            String display = current ? scope.currentExpression() : args.get("expression");
            String fieldName = args.get("name");
            String group = args.get("groupType");
            String type = args.get("deType");
            if (!current && (fieldName == null || fieldName.isBlank() || fieldName.length() > 128 || !("q".equals(group) || "d".equals(group))
                    || type == null || !type.matches("[012357]"))) return invalid();
            try {
                fields.bindCandidate(display, current ? 0 : Integer.parseInt(type), current || scope.preserveType());
            } catch (CalcFieldInputs.Ambiguous ambiguity) {
                return AiToolProtocol.result(Map.of("status", "CLARIFY_FIELD", "choices", ambiguity.options));
            } catch (IllegalArgumentException invalid) { return invalid(); }
            String bound = fields.target.getOriginName();
            try {
                fields.bindPreviewFields(draft);
            } catch (IllegalArgumentException invalidSibling) {
                return verdict("PREVIEW_FAILED", "dataset_preview_failed", display);
            }
            if (!Collections.disjoint(fields.candidateArguments, scope.originalOutputs())) return invalidArgument();
            if (!Collections.disjoint(fields.dependencyArguments, scope.originalOutputs()))
                return verdict("PREVIEW_FAILED", "dataset_preview_failed", display);
            if (scope.sqlPreviewUnavailable()) {
                // These SQL nodes cannot be compiled for preview. Never offer an unchecked identifier.
                if (!fields.candidateArguments.isEmpty()) return invalidArgument();
                if (!fields.dependencyArguments.isEmpty()) return verdict("PREVIEW_FAILED", "dataset_preview_failed", display);
                return blockedPreview(display, "dataset_preview_failed", "SQL_NODE_PREVIEW_UNAVAILABLE");
            }
            // Keep the diagnostic baseline independent of aliases/SQL expansion mutated by a failed preview.
            String snapshot = CalcFieldCanvas.json(draft);
            Runnable guard = () -> {
                active.run();
                authorize(context);
                if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
            };
            guard.run();
            String validation;
            try {
                validation = preview.previewCalcField(draft, scope.target(), deadline);
            } catch (Exception failure) {
                guard.run();
                var diagnosis = AiPreviewFailure.diagnose(failure, scope.dialect().adapter(), context.isCross());
                String reason = previewFailure(failure, diagnosis.reason(), false);
                if (diagnosis.reason() == AiPreviewFailure.READ_ONLY_SETUP)
                    return blockedPreview(display, reason, diagnosis.reason().name());
                if (!"formula_execution_failed".equals(reason))
                    return verdict("PREVIEW_FAILED", reason, display, diagnosis.databaseError());
                // Only attribute a Provider error to this candidate if the same authorized preview
                // succeeds with a neutral expression and all joins and siblings still present.
                var baseline = CalcFieldCanvas.copy(snapshot);
                baseline.getAllFields().stream().filter(f -> f.getId() == scope.target()).findFirst().orElseThrow().setOriginName("1");
                String control;
                try {
                    control = preview.previewCalcField(baseline, scope.target(), deadline);
                } catch (Exception other) {
                    guard.run();
                    // A failed control diagnoses the dataset, not the proposed expression.
                    var baselineFailure = AiPreviewFailure.diagnose(other, scope.dialect().adapter(), context.isCross());
                    return verdict("PREVIEW_FAILED", previewFailure(other, baselineFailure.reason(), true),
                            display, baselineFailure.databaseError());
                }
                guard.run();
                if (!"DETAIL_PASS".equals(control) && !"NO_PREVIEW_ROWS".equals(control))
                    return verdict("PREVIEW_FAILED", "dataset_preview_failed", display);
                return verdict("INVALID", reason, display, diagnosis.databaseError());
            }
            guard.run();
            if ("INVALID".equals(validation)) return invalidArgument();
            if ("DATASET_PREVIEW_FAILED".equals(validation)) return verdict("PREVIEW_FAILED", "dataset_preview_failed", display);
            if ("PREVIEW_UNAVAILABLE".equals(validation))
                return verdict("PREVIEW_FAILED", "preview_unavailable", display);
            return boundVerdict(validation, display, bound);
        };
    }

    private static String boundVerdict(String validation, String display, String bound) {
        if (!canApply(validation))
            throw AiErrors.diagnostic("tool_result_invalid", "TOOL_RESULT", null, "invalid_verdict");
        return AiToolProtocol.result(Map.of("status", validation, "code", "", "expression", display, "boundExpression", bound));
    }

    private static String previewFailure(Exception error, AiPreviewFailure reason, boolean neutralFormula) {
        if (error instanceof AiErrors.Failure known
                && !Set.of("upstream_failed", "connection_failed", "provider_unavailable").contains(known.safeCode())) throw known;
        return switch (reason) {
            case ACCESS_DENIED -> throw AiErrors.error("forbidden");
            case SCOPE_CHANGED -> throw AiErrors.error("scope_changed");
            case AUTHENTICATION -> "preview_authentication_failed";
            case PERMISSION -> "preview_permission_denied";
            case CONNECTION -> "preview_connection_failed";
            case TIMEOUT -> "preview_timeout";
            case READ_ONLY_SETUP, UNKNOWN_TABLE, FAILED -> neutralFormula ? "dataset_preview_failed" : "preview_unavailable";
            case UNKNOWN_COLUMN, AMBIGUOUS_COLUMN, SYNTAX, FUNCTION, TYPE, DATA, GROUPING, VALIDATION ->
                    neutralFormula ? "dataset_preview_failed" : "formula_execution_failed";
        };
    }

    private static String blockedPreview(String expression, String code, String reason) {
        return AiToolProtocol.result(Map.of("status", "PREVIEW_FAILED", "code", code, "expression", expression, "reason", reason));
    }

    private static String verdict(String status, String reason, String expression) {
        return verdict(status, reason, expression, null);
    }

    private static String verdict(String status, String reason, String expression, String databaseError) {
        var feedback = new LinkedHashMap<>(Map.of("status", status, "code", reason, "expression", expression));
        if (databaseError != null) feedback.put("databaseError", databaseError);
        return AiToolProtocol.result(feedback);
    }

    private static String invalidArgument() {
        return AiToolProtocol.result(Map.of("status", "INVALID", "code", "invalid_formula", "argumentRejected", true));
    }

    private static String invalid() {
        return AiToolProtocol.result(Map.of("status", "INVALID", "code", "invalid_formula"));
    }

    @Override public String proposedContent(String tool, Map<String, String> arguments) {
        return PROPOSE.equals(tool) ? arguments.get("expression") : null;
    }

    @Override public String modelToolResult(String name, String result) {
        if (!PROPOSE.equals(name) && !REVALIDATE.equals(name)) return result;
        try {
            var feedback = CalcFieldCanvas.JSON.readTree(result);
            if ("CLARIFY_FIELD".equals(feedback.path("status").asText())) return result;
            var correction = new LinkedHashMap<String, Object>();
            correction.put("status", feedback.path("status").asText());
            correction.put("code", feedback.path("code").asText());
            if (feedback.hasNonNull("reason")) correction.put("reason", feedback.get("reason").asText());
            if (feedback.path("argumentRejected").asBoolean())
                correction.put("message", AiPromptResources.section("tools/editor.md", "calc_argument_invalid"));
            if (feedback.hasNonNull("function")) correction.put("function", feedback.get("function").asText());
            if (feedback.hasNonNull("databaseError")) correction.put("databaseError", feedback.get("databaseError").asText());
            return AiToolProtocol.result(correction);
        } catch (java.io.IOException malformed) { throw AiErrors.error("tool_result_invalid"); }
    }

    @Override public Map<String, Object> historicalEvidence(Context original, HistoricalStep step, HistoricalFields fields) {
        if (!(PROPOSE.equals(step.name()) || REVALIDATE.equals(step.name())) || !"SUCCEEDED".equals(step.status()) || step.result() == null) return Map.of();
        try {
            var feedback = CalcFieldCanvas.JSON.readTree(modelToolResult(step.name(), step.result()));
            var evidence = new LinkedHashMap<String, Object>();
            // The model supplied this expression. The normalized display and private binding belong to the editor.
            evidence.put("expression", REVALIDATE.equals(step.name()) ? ((Draft) original.sceneState()).currentExpression() : step.parameters().get("expression"));
            evidence.put("status", feedback.path("status").asText());
            if (feedback.hasNonNull("code") && !feedback.path("code").asText().isBlank())
                evidence.put("code", feedback.get("code").asText());
            if (feedback.hasNonNull("function")) evidence.put("function", feedback.get("function").asText());
            return evidence;
        } catch (java.io.IOException malformed) { throw AiErrors.error("tool_result_invalid"); }
    }

    @Override public String visibleToolResult(String name, String result) {
        try {
            var visible = (com.fasterxml.jackson.databind.node.ObjectNode) CalcFieldCanvas.JSON.readTree(result);
            visible.remove(List.of("boundExpression", "databaseError", "argumentRejected", "reason"));
            return visible.toString();
        } catch (java.io.IOException invalid) { throw AiErrors.error("tool_result_invalid"); }
    }

    @Override public String invalidToolResultCode(String name, String result) {
        if (!REVALIDATE.equals(name)) return AiConversationScene.super.invalidToolResultCode(name, result);
        try {
            String code = CalcFieldCanvas.JSON.readTree(result).path("code").asText();
            return "formula_execution_failed".equals(code) ? "formula_execution_failed" : "invalid_formula";
        } catch (java.io.IOException malformed) { throw AiErrors.error("tool_result_invalid"); }
    }

    @Override public boolean retainToolFailure(String name, String result) {
        if (!PROPOSE.equals(name)) return false;
        try {
            String status = CalcFieldCanvas.JSON.readTree(result).path("status").asText();
            return "INVALID".equals(status) || "PREVIEW_FAILED".equals(status);
        } catch (java.io.IOException malformed) { throw AiErrors.error("tool_result_invalid"); }
    }

    @Override public Result result(Context context, String text, List<Tool> tools, String editorId, String draftVersion) {
        CalcFieldSuggestion candidate = null;
        for (var tool : tools) {
            if (!PROPOSE.equals(tool.name()) || !"SUCCEEDED".equals(tool.status())) continue;
            var args = tool.parameters();
            try {
                var feedback = CalcFieldCanvas.JSON.readTree(tool.result());
                String status = feedback.path("status").asText();
                if ("CLARIFY_FIELD".equals(status)) {
                    candidate = null;
                    continue;
                }
                String expression = feedback.path("expression").asText();
                if (expression.isEmpty()) {
                    if (canApply(status)) throw AiErrors.error("tool_result_invalid");
                    expression = args.get("expression");
                }
                candidate = new CalcFieldSuggestion(expression, args.get("name"), args.get("groupType"),
                        args.get("deType").matches("[012357]") ? Integer.parseInt(args.get("deType")) : 0, status, feedback.path("code").asText(),
                        canApply(status) ? feedback.path("boundExpression").asText(null) : null, feedback.path("function").asText(null));
            } catch (java.io.IOException malformed) { throw AiErrors.error("tool_result_invalid"); }
        }
        return new Result(candidate == null ? "EXPLANATION" : "CALC_FIELD_SUGGESTION", text, null, context.resourceId(),
                context.resourceName(), context.revision(), editorId, draftVersion, List.of(), candidate);
    }

    @Override public boolean applicable(Result result) {
        return result.calcField() != null && canApply(result.calcField().validation());
    }

    static boolean canApply(String validation) {
        return "DETAIL_PASS".equals(validation) || "NO_PREVIEW_ROWS".equals(validation)
                || "AGGREGATE_PLACEHOLDER".equals(validation);
    }
}
