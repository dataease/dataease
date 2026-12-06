package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.dialect.DialectGuideTools;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.ai.tool.datasource.DatasetSqlTableSearch;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.ai.conversation.AiConversationDtos.PreviewOutcome;
import io.dataease.utils.JsonUtil;
import io.dataease.datasource.manage.DatasourceRelationManage;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** The dataset editor delivers a draft. Run and Save remain explicit editor operations. */
@Component
public class AiDatasetSqlScene extends AbstractSqlConversationScene {
    private static final String INSTRUCTION = AiPromptResources.read("editor-dataset-sql.md");
    private static final AiToolProtocol.Definition PROPOSE = AiTool.readOnly("tools/dataset-sql.md", "propose_sql", "sql");
    private final AiQueryDialect dialects;
    @Autowired
    private DatasetSqlPreviewEvidence previews;

    record PreviewTurn(DatasetSqlPreviewEvidence.Diagnosis diagnosis, int revision, int currentRevision,
                       boolean targetChanged) implements SceneState {
        PreviewOutcome outcome() { return diagnosis.currentOutcome(); }
        boolean changed() { return targetChanged || revision != currentRevision; }
        boolean mayCheckObjects() {
            var outcome = outcome();
            return outcome == PreviewOutcome.UNKNOWN_TABLE || outcome == PreviewOutcome.UNKNOWN_COLUMN
                    || outcome == PreviewOutcome.AMBIGUOUS_COLUMN || outcome == PreviewOutcome.SYNTAX;
        }
    }

    private static PreviewTurn preview(Context context) {
        return context.sceneState() instanceof PreviewTurn preview ? preview : null;
    }

    public AiDatasetSqlScene(AiDatasourceTools metadata, AiQueryDialect dialects, DatasetSqlSemanticTools semantics, DatasourceRelationManage relations) {
        super(metadata, editorTools(metadata, dialects, semantics, relations));
        this.dialects = dialects;
    }

    private static List<AiTool<AiDatasourceTools.Scope>> editorTools(AiDatasourceTools metadata, AiQueryDialect dialects,
                                                                    DatasetSqlSemanticTools semantics, DatasourceRelationManage relations) {
        Function<AiDatasourceTools.Scope, AiQueryDialect.Dialect> authorizedDialect = scope ->
                authorizedDialect(dialects, metadata.authorize(scope), scope);
        return List.of(semantics.search(), DatasetSqlTableSearch.tool(metadata), semantics.fields(), semantics.namedFields(),
                DatasetSqlRelations.tool(metadata, relations), DatasetSqlGuide.tool(authorizedDialect),
                DialectGuideTools.list(authorizedDialect), DialectGuideTools.read(authorizedDialect));
    }

    private static AiQueryDialect.Dialect authorizedDialect(AiQueryDialect dialects, AiDatasourceTools.Datasource source,
                                                           AiDatasourceTools.Scope scope) {
        var execution = dialects.execution(source.type(), scope.isCross());
        var dialect = dialects.withVersion(execution, scope.executionVersion());
        if (variableDialect(source.type(), scope.isCross()) && !execution.fingerprint(dialect).equals(scope.dialectFingerprint()))
            throw AiErrors.error("scope_changed");
        return dialect;
    }

    @Override protected AiDatasourceTools.Scope scope(Context context) {
        String version = context.revision();
        int separator = version.lastIndexOf(':');
        String sourceRevision = separator < 0 ? version : version.substring(0, separator);
        return AiDatasourceTools.Scope.editor(context.resourceId(), sourceRevision, context.isCross(), context.executionVersion(),
                separator < 0 ? null : version.substring(separator + 1));
    }

    @Override public String code() { return "dataset-sql"; }
    @Override public List<AiToolProtocol.Definition> tools() {
        var definitions = new ArrayList<>(super.tools());
        definitions.add(PROPOSE);
        return List.copyOf(definitions);
    }
    @Override public int maxCallsPerReply() { return 11; }
    @Override public int toolBatchOrder(String tool) { return "search_registered_tables".equals(tool) ? -1 : 0; }
    @Override public boolean editorConversation() { return true; }
    @Override public boolean controlledEditorOutput() { return true; }
    @Override public String editorAnswer(Context context, String question, boolean hasSuggestion, List<AiConversationDtos.Tool> tools, Locale locale) {
        if (preview(context) == null && !hasSuggestion && tools.stream().noneMatch(tool -> "find_historical_step".equals(tool.name()))) {
            var explanation = DatasetSqlDraftExplanation.describe(question, context.sqlBasis());
            if (explanation != null) return DatasetSqlAuthorOutput.explanation(explanation, locale);
        }
        return DatasetSqlAuthorOutput.answer(context, preview(context), hasSuggestion, tools, locale);
    }
    @Override public String visibleToolResult(String name, String result, Locale locale) {
        return DatasetSqlAuthorOutput.toolResult(name, result, locale);
    }
    @Override public String pendingConfirmation(String name, String result) {
        return DatasetSqlAuthorOutput.pendingConfirmation(name, result);
    }
    @Override public void authorizeRetry(Context context) {
        var preview = preview(context);
        if (preview != null && preview.diagnosis().outcome() != null && preview.outcome() == null)
            throw AiErrors.error("scope_changed");
    }
    @Override public void authorizeCopyTarget(String target, boolean isCross) {
        if (target == null || !target.matches("[0-9]{1,20}")) throw AiErrors.error("invalid");
        var source = metadata.resolve(target);
        metadata.authorize(AiDatasourceTools.Scope.editor(target, source.revision(), isCross));
    }
    @Override protected String proposalStatus() { return "NOT_RUN"; }

    @Override protected boolean acceptsProposal(com.fasterxml.jackson.databind.JsonNode verdict) {
        return super.acceptsProposal(verdict) && verdict.path("referencesVerified").asBoolean(false);
    }

    @Override public ToolExecution beginTurn(Context context) {
        return beginTurn(context, null, List.of());
    }

    @Override public ToolExecution beginTurn(Context context, String question) {
        return beginTurn(context, question, List.of());
    }

    @Override public ToolExecution beginTurn(Context context, String question, List<AiConversationDtos.Tool> previousResults) {
        var scope = scope(context);
        var tools = beginTurn(context, scope);
        String basis = Objects.toString(context.sqlBasis(), "");
        var preview = preview(context);
        var confirmed = DatasetSqlAuthorOutput.confirmedOutput(question, previousResults);
        var tables = new DatasetSqlTurnTables(question, basis, confirmed.tables());
        var proposal = new AiTool<AiDatasourceTools.Scope>(PROPOSE, (authorizedScope, arguments, active, deadline) -> {
            if (context.resourceId().isBlank()) throw AiErrors.error("unsupported");
            var source = metadata.authorize(authorizedScope);
            var dialect = authorizedDialect(dialects, source, authorizedScope);
            var identifiers = DatasetSqlIdentifiers.forDialect(dialect.adapter(), scope.isCross(), source.type());
            if (!dialect.canGenerateDraft() || identifiers == null)
                return AiToolProtocol.result(DatasetSqlGuide.unsupported(dialect));
            var verdict = DatasetSqlProposal.verify(arguments.get("sql"), basis, question, confirmed.fingerprint(),
                    identifiers, authorizedScope, active, deadline);
            metadata.authorize(authorizedScope);
            return AiToolProtocol.result(verdict);
        });
        return (name, arguments, active, deadline) -> {
            if (preview != null && preview.outcome() != PreviewOutcome.SUCCESS
                    && (!preview.mayCheckObjects() || !List.of("propose_sql", "get_table_fields", "get_named_table_fields",
                    "read_sql_guide").contains(name))) {
                return AiToolProtocol.result(DatasetSqlProposal.rejected("preview_unconfirmed"));
            }
            if (PROPOSE.name().equals(name)) {
                if (preview == null && DatasetSqlDraftExplanation.requested(question))
                    return AiToolProtocol.result(DatasetSqlProposal.rejected("explanation_only"));
                return proposal.execute(scope, arguments, active, deadline);
            }
            if ("search_registered_tables".equals(name) || "search_physical_tables".equals(name)) {
                String grounded = tables.groundedTerms(arguments.get("terms"));
                if (grounded != null) {
                    if (grounded.isBlank()) return AiToolProtocol.result(DatasetSqlProposal.rejected("table_outside_task"));
                    arguments = Map.of("terms", grounded);
                }
            }
            var references = switch (name) {
                case "get_table_fields", "get_named_table_fields" -> List.of("table");
                case "read_relations" -> List.of("fromTable", "toTable");
                default -> List.<String>of();
            };
            if (!references.isEmpty() && references.stream().allMatch(arguments::containsKey)) {
                var source = metadata.authorize(scope);
                var dialect = authorizedDialect(dialects, source, scope);
                var identifiers = DatasetSqlIdentifiers.forDialect(dialect.adapter(), scope.isCross(), source.type());
                for (var parameter : references) if (!tables.includes(arguments.get(parameter), identifiers, deadline))
                    return AiToolProtocol.result(DatasetSqlProposal.rejected("table_outside_task"));
            }
            String result = tools.execute(name, arguments, active, deadline);
            tables.record(name, result);
            return result;
        };
    }

    @Override public Context resolve(AiConversationDtos.Open editor) {
        var sql = Objects.toString(editor.sql(), "");
        var context = resolve(Objects.toString(editor.resourceId(), ""), sql, Boolean.TRUE.equals(editor.isCross()));
        var names = editor.systemVariableNames() == null ? List.of() : editor.systemVariableNames();
        var preview = editor.preview();
        if (preview != null) validatePreview(editor, preview);
        ResourceRevision currentEditor = null;
        if (preview != null && preview.currentResourceId() != null) {
            if (!preview.currentResourceId().matches("[0-9]{1,20}") || preview.currentIsCross() == null) throw AiErrors.error("invalid");
            var current = metadata.resolve(preview.currentResourceId());
            currentEditor = new ResourceRevision(current.id(), current.revision(), preview.currentIsCross());
        }
        PreviewTurn run = null;
        if (preview != null) {
            var diagnosis = previews == null ? new DatasetSqlPreviewEvidence.Diagnosis(null, 0) : previews.verify(preview, sql, scope(context));
            boolean targetChanged = currentEditor != null
                    && (!currentEditor.id().equals(context.resourceId()) || currentEditor.isCross() != context.isCross());
            run = new PreviewTurn(diagnosis, preview.revision(), preview.currentRevision(), targetChanged);
        }
        return new Context(context.resourceId(), context.resourceName(), context.revision(),
                context.instruction() + "\n" + JsonUtil.toJSONString(Map.of("systemVariableNames", names)),
                context.selectedTables(), Boolean.TRUE.equals(editor.isCross()), currentEditor,
                run, context.executionVersion(), context.sqlBasis());
    }

    @Override public String instruction(Context context) {
        var preview = preview(context);
        if (preview == null) return context.instruction();
        var summary = new java.util.LinkedHashMap<String, Object>();
        summary.put("outcome", Objects.toString(preview.outcome(), "UNVERIFIED"));
        summary.put("resourceId", context.resourceId());
        summary.put("isCross", context.isCross());
        summary.put("revision", preview.revision());
        summary.put("currentRevision", preview.currentRevision());
        if (context.editorResource() != null) {
            summary.put("currentResourceId", context.editorResource().id());
            summary.put("currentIsCross", context.editorResource().isCross());
        }
        return context.instruction() + "\n" + JsonUtil.toJSONString(Map.of("manualPreview", summary));
    }

    @Override public Context restoreTaskContext(Context context, String input) {
        if (context.sqlBasis() != null || context.resourceId().isBlank() || input == null) return context;
        return new Context(context.resourceId(), context.resourceName(), context.revision(), context.instruction(),
                context.selectedTables(), context.isCross(), context.editorResource(), null, context.executionVersion(), input);
    }

    @Override public void authorize(Context context) {
        if (context.resourceId().isBlank()) {
            metadata.authorizeUnbound();
        } else {
            var scope = scope(context);
            var source = metadata.authorize(scope);
            if (variableDialect(source.type(), context.isCross())) authorizedDialect(dialects, source, scope);
        }
        var current = context.editorResource();
        if (current != null && (!current.id().equals(context.resourceId()) || current.isCross() != context.isCross()))
            metadata.authorize(AiDatasourceTools.Scope.editor(current.id(), current.revision(), current.isCross()));
    }

    private static void validatePreview(AiConversationDtos.Open editor, AiConversationDtos.SqlPreview preview) {
        if (editor.resourceId() == null || editor.resourceId().isBlank() || !editor.resourceId().equals(preview.resourceId())
                || preview.isCross() == null || preview.isCross() != Boolean.TRUE.equals(editor.isCross())
                || editor.sql() == null || editor.sql().isBlank()
                || preview.revision() == null || preview.currentRevision() == null
                || preview.revision() < 0 || preview.currentRevision() < preview.revision()) throw AiErrors.error("invalid");
    }

    @Override protected String unboundInstruction(String sql) {
        return INSTRUCTION + "\n" + JsonUtil.toJSONString(Map.of("selection", "NONE", "sqlGenerationSupported", false, "sqlBasis", sql));
    }

    @Override protected Context resolve(String resourceId, String sql, boolean isCross) {
        if (resourceId.isBlank())
            return new Context("", "", "unbound", unboundInstruction(sql), null, isCross, null, null, null, sql);
        return super.resolve(resourceId, sql, isCross);
    }

    // Native built-ins and cross-source Calcite already have a fixed dialect in this resource scope.
    private static boolean variableDialect(String sourceType, boolean isCross) {
        return !isCross && (DatasourceConfiguration.usesDeEngine(sourceType)
                || Arrays.stream(DatasourceConfiguration.DatasourceType.values()).noneMatch(type -> type.getType().equals(sourceType)));
    }

    @Override protected Context boundContext(AiDatasourceTools.Datasource source, String sql, boolean isCross) {
        var execution = dialects.execution(source.type(), isCross);
        var version = metadata.editorDatabaseVersion(source, execution);
        var dialect = dialects.withVersion(execution, version);
        String connector = isCross || DatasourceConfiguration.usesDeEngine(source.type())
                ? dialects.connectorName(source.type()) : dialect.displayName();
        var names = DatasetSqlIdentifiers.forDialect(dialect.adapter(), isCross, source.type());
        var context = new java.util.LinkedHashMap<String, Object>(Map.of(
                "resourceName", Objects.toString(source.name(), ""), "sourceConnector", connector,
                "executionDialect", dialect.displayName(), "dialectReferenceAvailable", dialect.supported(),
                "sqlGenerationSupported", dialect.canGenerateDraft() && names != null, "sqlBasis", sql));
        if (names != null) context.put("physicalIdentifierExample", names.quote("Physical.Name"));
        String guidance = AiDatasourceTools.addEditorDatabaseVersion(context, execution.type(), version);
        String instruction = INSTRUCTION + guidance + "\n" + JsonUtil.toJSONString(context);
        String revision = variableDialect(source.type(), isCross) ? source.revision() + ":" + execution.fingerprint(dialect) : source.revision();
        return new Context(source.id(), source.name(), revision, instruction, null, isCross, null, null, version, sql);
    }

    @Override public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools,
                                                       String editorId, String draftVersion) {
        var result = super.result(context, text, tools, editorId, draftVersion);
        if (result.sql() == null) return result;
        return new AiConversationDtos.Result(result.type(), text, result.sql(), result.resourceId(), result.resourceName(),
                result.resourceVersion(), editorId, draftVersion, DatasetSqlEvidence.forProposal(tools, result.sql()));
    }

    @Override public Map<String, Object> historicalEvidence(Context original, HistoricalStep step, HistoricalFields fields) {
        String result = "SUCCEEDED".equals(step.status()) ? step.result() : null;
        if ("get_table_fields".equals(step.name()) || "get_named_table_fields".equals(step.name()))
            return DatasetSqlEvidence.historicalFields(step.parameters().get("table"), result, fields);
        return DatasetSqlEvidence.historicalOutcome(step.name(), result);
    }

    @Override public String proposedContent(String tool, Map<String, String> arguments) {
        return "propose_sql".equals(tool) ? arguments.get("sql") : null;
    }

}
