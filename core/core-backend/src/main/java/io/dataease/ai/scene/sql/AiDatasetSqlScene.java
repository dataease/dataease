package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.dialect.DialectGuideTools;
import io.dataease.ai.engine.conversation.EditorDialogue;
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
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.datasource.manage.DatasourceRelationManage;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import net.sf.jsqlparser.parser.CCJSqlParserConstants;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.TokenMgrException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** A one-row preview checks a draft. Applying, running and saving in the editor remain explicit. */
@Component
public class AiDatasetSqlScene extends AbstractSqlConversationScene {
    private static final String INSTRUCTION = AiPromptResources.read("editor-dataset-sql.md");
    private static final AiToolProtocol.Definition PROPOSE = AiTool.readOnly("tools/dataset-sql.md", "propose_sql", "sql").asEditorProposal();
    // Parameters, nonstandard quoting, comments and adjacent literals can make whitespace significant.
    private static final Pattern EXACT_LAYOUT = Pattern.compile("[$\\\\\\[]|--|/\\*|'\\s+'");
    private final AiQueryDialect dialects;
    private final DatasetSqlSemanticTools semantics;
    private final DatasetDataManage datasets;
    @Autowired
    private DatasetSqlPreviewEvidence previews;
    @Autowired
    private DatasetSqlStatistics statistics;
    @Value("${dataease.ai.sql.literal-match:false}")
    private boolean literalMatch;

    private record SqlState(PreviewTurn preview, String variables, Map<String, String> systemVariableIds,
                            Set<String> registeredTables, DatasetSqlStatistics.Permit sampling) implements SceneState {}

    record PreviewTurn(DatasetSqlPreviewEvidence.Diagnosis diagnosis, int revision, int currentRevision) {
        PreviewOutcome outcome() { return diagnosis.currentOutcome(); }
    }

    private static PreviewTurn preview(Context context) {
        return context.sceneState() instanceof SqlState state ? state.preview() : null;
    }

    public AiDatasetSqlScene(AiDatasourceTools metadata, AiQueryDialect dialects, DatasetSqlSemanticTools semantics,
                             DatasourceRelationManage relations, DatasetDataManage datasets) {
        super(metadata, editorTools(metadata, dialects, semantics, relations));
        this.dialects = dialects;
        this.semantics = semantics;
        this.datasets = Objects.requireNonNull(datasets);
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
    @Override public SharedPrompt sharedPrompt() { return SharedPrompt.DATASET_EDITOR; }
    @Override public List<AiToolProtocol.Definition> tools() {
        var definitions = new ArrayList<>(super.tools());
        definitions.add(PROPOSE);
        return List.copyOf(definitions);
    }
    @Override public int maxCallsPerReply() { return 11; }
    @Override public int toolBatchOrder(String tool) { return "search_registered_tables".equals(tool) ? -1 : 0; }
    @Override public boolean editorConversation() { return true; }
    @Override public boolean hideToolInputs() { return true; }
    @Override public String visibleToolResult(String name, String result, Locale locale) {
        return DatasetSqlAuthorOutput.toolResult(name, result, locale);
    }
    @Override public String invalidToolResultCode(String name, String result) {
        return DatasetSqlAuthorOutput.invalidToolResultCode(name, result, super.invalidToolResultCode(name, result));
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
        return verdict.path("referencesVerified").asBoolean(false)
                && (super.acceptsProposal(verdict) || DatasetSqlValidation.OUTCOMES.contains(verdict.path("status").asText()));
    }

    @Override public ToolExecution beginTurn(Context context) {
        return beginTurn(context, (String) null);
    }

    @Override public ToolExecution beginTurn(Context context, String question) {
        return beginTurn(context, question, List.of());
    }

    @Override public ToolExecution beginTurn(Context context, String question, List<String> previousReadTables) {
        var scope = scope(context);
        var tools = beginTurn(context, scope);
        String basis = Objects.toString(context.sqlBasis(), "");
        var state = context.sceneState() instanceof SqlState editor ? editor : new SqlState(null, null, Map.of(), Set.of(), null);
        // Starting or retrying an editor turn can be a different request from opening it.
        var samples = state.sampling() != null && question != null && DatasetSqlStatistics.directRequest()
                ? statistics.new Turn(scope, state.sampling(), literalMatch ? DatasetSqlLiterals.from(question) : null) : null;
        var tables = new DatasetSqlTurnTables(metadata, scope, question, basis, previousReadTables, state.registeredTables());
        var proposal = new AiTool<AiDatasourceTools.Scope>(PROPOSE, (authorizedScope, arguments, active, deadline) -> {
            if (context.resourceId().isBlank()) throw AiErrors.error("tool_datasource_required");
            var source = metadata.authorize(authorizedScope);
            var dialect = authorizedDialect(dialects, source, authorizedScope);
            var identifiers = DatasetSqlIdentifiers.forDialect(dialect, scope.isCross());
            if (!dialect.canGenerateDraft() || identifiers == null)
                return AiToolProtocol.result(DatasetSqlGuide.unsupported(dialect));
            String sql = arguments.get("sql");
            var candidate = new DatasetSqlProposal(identifiers, authorizedScope, tables, active, deadline);
            var rejection = candidate.checkReferences(sql);
            authorize(context);
            if (rejection != null) return AiToolProtocol.result(rejection);
            active.run();
            String engine = context.isCross() ? source.type() : identifiers.engine();
            var verdict = DatasetSqlValidation.preview(datasets, context, sql, state.variables(), state.systemVariableIds(),
                    engine, source.type(), candidate, deadline);
            active.run();
            authorize(context);
            return AiToolProtocol.result(verdict);
        });
        return (name, arguments, active, deadline) -> {
            if (PROPOSE.name().equals(name)) return proposal.execute(scope, arguments, active, deadline);
            if ("search_physical_tables".equals(name)) {
                String terms = tables.physicalTerms(arguments.get("terms"));
                if (terms != null) {
                    if (terms.isBlank()) return AiToolProtocol.result(Map.of("status", "CLARIFY_SEARCH_TERM"));
                    arguments = Map.of("terms", terms);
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
                var identifiers = DatasetSqlIdentifiers.forDialect(dialect, scope.isCross());
                for (var parameter : references) if (!tables.includes(arguments.get(parameter), identifiers, deadline))
                    return AiToolProtocol.result(DatasetSqlProposal.rejected("table_outside_task"));
                if (samples != null && ("get_table_fields".equals(name) || "get_named_table_fields".equals(name))
                        && DatasetSqlSample.supports(source.type())) {
                    if ("get_named_table_fields".equals(name) && samples.literalsEnabled())
                        return semantics.namedFields((table, result) -> samples.append(source, result, active, deadline, table))
                                .execute(scope, arguments, active, deadline);
                    String result = tools.execute(name, arguments, active, deadline);
                    return samples.append(source, result, active, deadline, null);
                }
            }
            String result = tools.execute(name, arguments, active, deadline);
            if (samples != null && ("search_registered_tables".equals(name) || "search_physical_tables".equals(name)))
                return samples.coverage(result, active, deadline);
            return result;
        };
    }

    @Override public Context resolve(AiConversationDtos.Open editor) {
        var sql = Objects.toString(editor.sql(), "");
        var context = resolve(Objects.toString(editor.resourceId(), ""), sql, Boolean.TRUE.equals(editor.isCross()));
        var names = editor.systemVariableNames() == null ? List.of() : editor.systemVariableNames();
        var ids = editor.systemVariableIds();
        if (ids != null && !names.containsAll(ids.keySet())) throw AiErrors.error("invalid");
        var preview = editor.preview();
        if (preview != null) validatePreview(editor, preview);
        ResourceRevision currentEditor = null;
        if (preview != null && preview.currentResourceId() != null) {
            if (!preview.currentResourceId().matches("[0-9]{1,20}") || preview.currentIsCross() == null)
                throw AiErrors.error("sql_preview_invalid");
            var current = metadata.resolve(preview.currentResourceId());
            currentEditor = new ResourceRevision(current.id(), current.revision(), preview.currentIsCross());
        }
        PreviewTurn run = null;
        if (preview != null) {
            var diagnosis = previews == null ? DatasetSqlPreviewEvidence.Diagnosis.UNVERIFIED : previews.verify(preview, sql, scope(context));
            run = new PreviewTurn(diagnosis, preview.revision(), preview.currentRevision());
        }
        var catalog = context.resourceId().isBlank() ? DatasetSqlSemanticTools.Catalog.EMPTY : semantics.catalog(scope(context));
        String instruction = context.instruction() + "\n" + JsonUtil.toJSONString(Map.of("systemVariableNames", names));
        if (!catalog.tables().isEmpty()) instruction += "\n" + catalog.prompt();
        var sampling = statistics != null && !context.isCross() && !context.resourceId().isBlank() ? statistics.permit() : null;
        if (sampling != null && literalMatch) instruction += "\n" + AiPromptResources.section("tools/dataset-sql.md", "literalSupport");
        return new Context(context.resourceId(), context.resourceName(), context.revision(), instruction,
                context.selectedTables(), Boolean.TRUE.equals(editor.isCross()), currentEditor,
                new SqlState(run, editor.sqlVariableDetails(), ids == null ? Map.of() : ids, catalog.tables(), sampling),
                context.executionVersion(), context.sqlBasis());
    }

    @Override public TurnFacts turnFacts(Context context) {
        var now = ZonedDateTime.now();
        var date = Map.<String, Object>of("serverDate", now.toLocalDate().toString(), "serverTimeZone", now.getZone().getId());
        var preview = preview(context);
        if (preview == null) return new TurnFacts(date, Map.of());
        var outcome = preview.outcome();
        var summary = new LinkedHashMap<String, Object>();
        summary.put("outcome", Objects.toString(outcome, "UNVERIFIED"));
        summary.put("resourceId", context.resourceId());
        summary.put("isCross", context.isCross());
        summary.put("revision", preview.revision());
        summary.put("currentRevision", preview.currentRevision());
        if (context.editorResource() != null) {
            summary.put("currentResourceId", context.editorResource().id());
            summary.put("currentIsCross", context.editorResource().isCross());
        }
        // The query diagnostic belongs only to the current request. History keeps the outcome and SQL basis.
        var current = new LinkedHashMap<>(summary);
        if (outcome != null && preview.diagnosis().databaseError() != null)
            current.put("databaseError", preview.diagnosis().databaseError());
        var facts = new LinkedHashMap<String, Object>();
        facts.put("manualPreview", current);
        facts.putAll(date);
        return new TurnFacts(facts,
                Map.of("manualPreview", summary, "sqlBasis", EditorDialogue.excerpt(context.sqlBasis())));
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
                || preview.revision() < 0 || preview.currentRevision() < preview.revision()) throw AiErrors.error("sql_preview_invalid");
    }

    @Override protected String unboundInstruction(String sql) {
        return INSTRUCTION + "\n" + AiPromptResources.section("conversation.md", "unselected") + "\n"
                + JsonUtil.toJSONString(Map.of("selection", "NONE", "sqlGenerationSupported", false, "sqlBasis", sql));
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
        source.checkExecutionMode(isCross);
        var execution = dialects.execution(source.type(), isCross);
        var version = metadata.editorDatabaseVersion(source, execution);
        var dialect = dialects.withVersion(execution, version);
        String connector = isCross || DatasourceConfiguration.usesDeEngine(source.type())
                ? dialects.connectorName(source.type()) : dialect.displayName();
        var names = DatasetSqlIdentifiers.forDialect(dialect, isCross);
        var context = new java.util.LinkedHashMap<String, Object>(Map.of(
                "selection", "SELECTED", "resourceName", Objects.toString(source.name(), ""), "sourceConnector", connector,
                "executionDialect", dialect.displayName(), "dialectReferenceAvailable", dialect.supported(),
                "sqlGenerationSupported", dialect.canGenerateDraft() && names != null, "sqlBasis", sql));
        if (names != null) {
            context.put("physicalIdentifierExample", names.quote("Physical.Name"));
            if (names.requiresQuoting()) context.put("physicalIdentifiersRequireQuoting", true);
        }
        String guidance = AiDatasourceTools.addEditorDatabaseVersion(context, execution.type(), version);
        if ("sqlServer".equals(execution.type()))
            guidance += "\n" + AiPromptResources.section("tools/dataset-sql.md", "sqlserver.ordering");
        String instruction = INSTRUCTION + guidance + "\n" + JsonUtil.toJSONString(context);
        String revision = variableDialect(source.type(), isCross) ? source.revision() + ":" + execution.fingerprint(dialect) : source.revision();
        return new Context(source.id(), source.name(), revision, instruction, null, isCross, null, null, version, sql);
    }

    @Override public AiConversationDtos.Result result(Context context, String text, List<AiConversationDtos.Tool> tools,
                                                       String editorId, String draftVersion) {
        var result = super.result(context, text, tools, editorId, draftVersion);
        if (result.sql() == null) return result;
        var proposal = DatasetSqlEvidence.forProposal(tools, result.sql());
        return new AiConversationDtos.Result(result.type(), text, result.sql(), result.resourceId(), result.resourceName(),
                result.resourceVersion(), editorId, draftVersion, proposal.tables(), null, null, proposal.validation(), proposal.reason());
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

    public static boolean previewed(AiConversationDtos.Result candidate) {
        return candidate.sqlValidation() != null && DatasetSqlValidation.OUTCOMES.contains(candidate.sqlValidation());
    }

    /** Compare only layout. Never rewrite the SQL used for preview or application. */
    public static boolean matchesPreview(AiConversationDtos.Result candidate, String sql) {
        if (!previewed(candidate)) return false;
        String original = candidate.sql();
        if (original.equals(sql)) return true;
        if (sql.length() > 16000 || EXACT_LAYOUT.matcher(original).find() || EXACT_LAYOUT.matcher(sql).find()) return false;
        try {
            var left = CCJSqlParserUtil.newParser(original);
            var right = CCJSqlParserUtil.newParser(sql);
            while (true) {
                var a = left.getNextToken();
                var b = right.getNextToken();
                if (a.specialToken != null || b.specialToken != null || a.kind != b.kind || !a.image.equals(b.image)) return false;
                // A hash outside a string can start a line comment in MySQL.
                if (a.kind != CCJSqlParserConstants.S_CHAR_LITERAL && a.image.contains("#")) return false;
                if (a.kind == CCJSqlParserConstants.EOF) return true;
            }
        } catch (TokenMgrException unsupported) {
            return false;
        }
    }

}
