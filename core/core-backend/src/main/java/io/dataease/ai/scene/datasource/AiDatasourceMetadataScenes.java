package io.dataease.ai.scene.datasource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.engine.task.AiBusinessTaskScene;
import io.dataease.ai.engine.task.AiTaskManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.utils.LogUtil;
import io.dataease.api.ds.DatasourceMetadataAiApi.*;
import io.dataease.api.ds.DatasourceRelationApi.*;
import io.dataease.api.ds.DatasourceSemanticApi.TableSemantic;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.DatasourceRelationManage;
import io.dataease.datasource.manage.DatasourceSemanticManage;
import io.dataease.datasource.manage.DatasourceSemanticManage.SemanticSuggestion;
import io.dataease.datasource.manage.DatasourceSemanticManage.FieldSuggestion;
import io.dataease.datasource.server.DatasourceMetadataSource;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import io.dataease.system.manage.CorePermissionManage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

@Component
public class AiDatasourceMetadataScenes {
    private static final int MAX_TABLES = 30;
    private final ObjectProvider<AiTaskManage> tasks;
    private final AiAccess access;
    private final ObjectProvider<InteractiveAuthApi> authorization;
    private final CorePermissionManage permissions;
    private final DatasourceMetadataSource physical;
    private final DatasourceRelationManage relations;
    private final DatasourceSemanticManage semantics;
    private final ObjectMapper json;

    public AiDatasourceMetadataScenes(ObjectProvider<AiTaskManage> tasks, AiAccess access,
                                      ObjectProvider<InteractiveAuthApi> authorization, CorePermissionManage permissions,
                                      DatasourceMetadataSource physical, DatasourceRelationManage relations,
                                      DatasourceSemanticManage semantics, ObjectMapper json) {
        this.tasks = tasks;
        this.access = access;
        this.authorization = authorization;
        this.permissions = permissions;
        this.physical = physical;
        this.relations = relations;
        this.semantics = semantics;
        this.json = json;
    }

    public Task submit(Long datasourceId, Kind kind, List<String> tables, String submissionKey) {
        return view(tasks.getObject().submitBusiness(code(kind), datasourceId.toString(), tables, submissionKey));
    }

    public Task status(Long datasourceId, Kind kind, StatusRequest request) {
        if (request.submissionKey() != null) {
            return view(tasks.getObject().lookupBusiness(code(kind), datasourceId.toString(), request.submissionKey(), request.tables()));
        }
        return view(tasks.getObject().businessStatus(code(kind), datasourceId.toString(), request.taskId(), request.includeLatest()));
    }

    @Bean
    AiBusinessTaskScene datasourceRelationTask() {
        return new MetadataScene(Kind.RELATION);
    }

    @Bean
    AiBusinessTaskScene datasourceSemanticTask() {
        return new MetadataScene(Kind.SEMANTIC);
    }

    private static String code(Kind kind) {
        return kind == Kind.RELATION ? "datasource-relations" : "datasource-semantics";
    }

    private record Summary(int written, int skipped, int failed, String errorCode, String stackTrace, MetadataResult metadata, List<TableProgress> processed)
            implements AiBusinessTaskScene.BatchProgress {
        Summary(int written, int skipped, int failed, String errorCode, String stackTrace, MetadataResult metadata) {
            this(written, skipped, failed, errorCode, stackTrace, metadata, List.of());
        }

        Summary(int written, int skipped, int failed) { this(written, skipped, failed, null, null, null); }

        Summary table(int writes, String error, String trace, List<MetadataDetail> details) {
            var remaining = metadata.unprocessed();
            var all = new ArrayList<>(metadata.details());
            all.addAll(details);
            boolean changed = error == null && details.stream().anyMatch(d -> "changed".equals(d.reason()));
            var next = new MetadataResult(Kind.SEMANTIC, written + writes,
                    metadata.completed() + (writes > 0 && error == null ? 1 : 0),
                    metadata.partial() + (writes > 0 && error != null ? 1 : 0),
                    skipped + (writes == 0 && error == null && !changed ? 1 : 0), metadata.changed() + (changed ? 1 : 0),
                    failed + (writes == 0 && error != null ? 1 : 0), remaining.subList(1, remaining.size()), all);
            var completed = new ArrayList<TableProgress>();
            if (processed != null) completed.addAll(processed);
            String status = writes > 0 ? error == null ? "SUCCESS" : "PARTIAL" : error == null ? "SKIPPED" : "FAILED";
            completed.add(new TableProgress(remaining.getFirst(), status, null, null));
            return new Summary(next.written(), next.skipped(), next.failed(), error == null ? errorCode : error,
                    trace == null ? stackTrace : trace, next, completed);
        }

        Summary noWrite(String name, String reason, List<MetadataDetail> issues) {
            return table(0, issues.isEmpty() ? null : "metadata_invalid", null, tableDetails(name, reason, issues));
        }

        Summary failure(String name, String code, String trace, List<MetadataDetail> issues) {
            return table(0, code, trace, tableDetails(name, code, issues));
        }

        private static List<MetadataDetail> tableDetails(String name, String reason, List<MetadataDetail> issues) {
            var details = new ArrayList<>(issues);
            details.add(new MetadataDetail(null, name, null, null, reason));
            return details;
        }
    }

    private Task view(AiTaskManage.BusinessStatus task) {
        if (task == null) return null;
        Summary summary;
        try {
            summary = task.summary() == null ? new Summary(0, 0, 0) : json.readValue(task.summary(), Summary.class);
        } catch (java.io.IOException invalid) {
            throw AiErrors.error("response_invalid");
        }
        Status status = switch (task.status()) {
            case "QUEUED" -> Status.QUEUED;
            case "RUNNING" -> Status.RUNNING;
            case "COMPLETED" -> summary.failed() > 0 || summary.metadata() != null && summary.metadata().partial() > 0
                    ? Status.PARTIAL : Status.SUCCESS;
            case "CANCELLED" -> Status.CANCELLED;
            default -> summary.written() > 0 || summary.metadata() == null && summary.skipped() > 0 ? Status.PARTIAL : Status.FAILED;
        };
        String errorCode = task.errorCode() != null ? task.errorCode() : summary.errorCode();
        var preview = tasks.getObject().businessPreview(task);
        List<TableProgress> tables = preview == null ? List.of() : preview.tables();
        if (task.owned() && tables.isEmpty() && summary.metadata() != null && summary.metadata().kind() == Kind.SEMANTIC) {
            var saved = new ArrayList<TableProgress>();
            if (summary.processed() != null) saved.addAll(summary.processed());
            for (String name : summary.metadata().unprocessed()) {
                saved.add(new TableProgress(name, status == Status.RUNNING || status == Status.QUEUED
                        ? "QUEUED" : "CANCELLED", null, null));
            }
            tables = saved;
        }
        return new Task(task.id(), status, summary.written(), summary.skipped(), summary.failed(), errorCode,
                errorCode == null ? null : AiErrors.error(errorCode).getMessage(), null, task.owned(),
                status == Status.SUCCESS ? null : task.diagnosticId(), task.refreshAt(), summary.metadata(),
                preview == null ? null : preview.preview(), preview == null ? null : preview.summary(),
                preview == null ? 0 : preview.revision(), tables);
    }

    private final class MetadataScene implements AiBusinessTaskScene {
        private final Kind kind;

        private MetadataScene(Kind kind) {
            this.kind = kind;
        }

        @Override
        public String code() {
            return AiDatasourceMetadataScenes.code(kind);
        }

        @Override
        public void authorizeResource(String resourceId) {
            authorizedDatasource(resourceId, true);
        }

        private CoreDatasource authorizedDatasource(String resourceId, boolean statusRead) {
            Long id = Long.valueOf(resourceId);
            var owner = access.capture();
            try {
                checkPermission(owner, id);
            } catch (RuntimeException failure) {
                var safe = AiErrors.editorPermissionFailure(failure);
                // A failed permission read cannot settle the original submission or expose provider details.
                if (statusRead && safe instanceof AiErrors.Failure known && "permission_unconfirmed".equals(known.safeCode()))
                    throw DEException.of(ErrorCategory.INTERNAL, "i18n_error_internal").causedBy(failure);
                throw safe;
            }
            return physical.datasource(id);
        }

        @Override
        public ResourceClaim resourceClaim(String resourceId) {
            return new ResourceClaim(resourceId, "*", code());
        }

        @Override
        public Context resolveTask(String resourceId, String ignored, List<String> tables) {
            var source = authorizedDatasource(resourceId, false);
            if (tables == null || tables.isEmpty() || tables.size() > MAX_TABLES
                    || tables.stream().anyMatch(t -> t == null || t.isBlank() || t.length() > 512)) {
                throw AiErrors.error("metadata_selection_invalid");
            }
            var selected = tables.stream().distinct().toList();
            if (kind == Kind.RELATION && selected.size() < 2) throw AiErrors.error("metadata_selection_invalid");
            return new Context(resourceId, source.getName(), version(source), "", selected);
        }

        @Override
        public void authorize(Context context) {
            var source = authorizedDatasource(context.resourceId(), false);
            if (!context.revision().equals(version(source))) {
                throw AiErrors.error("scope_changed");
            }
        }

        @Override
        public BatchProgress initialProgress(Context context) {
            // Only the distinct count is known until the submitted names have been checked.
            if (kind != Kind.SEMANTIC) return null;
            return new Summary(0, 0, 0, null, null,
                    new MetadataResult(kind, 0, 0, 0, 0, 0, 0, List.of(), List.of(), context.selectedTables().size()));
        }

        @Override
        public void execute(Context context, Execution execution) {
            Long id = Long.valueOf(context.resourceId());
            if (kind == Kind.RELATION) runRelations(id, context.selectedTables(), execution);
            else runSemantics(id, context.selectedTables(), execution);
        }
    }

    private record Column(String name, String type, String comment) {}
    private record TableMetadata(String name, String comment, List<Column> fields) {}
    private record FieldTarget(String fieldName, boolean businessName, boolean description, boolean aliases) {}

    private record TableTarget(boolean description) {}

    private record SemanticInput(TableMetadata metadata, TableTarget table, List<FieldTarget> fields) {}

    private static <T> T metadataOperation(String code, java.util.function.Supplier<T> operation) {
        try {
            return operation.get();
        } catch (AiErrors.Failure known) {
            throw known;
        } catch (RuntimeException failure) {
            var error = AiErrors.error(code);
            error.initCause(failure);
            throw error;
        }
    }

    private TableMetadata metadata(io.dataease.dao.auto.entity.CoreDatasource source,
                                   io.dataease.extensions.datasource.dto.DatasetTableDTO table) {
        return new TableMetadata(table.getTableName(), table.getName(),
                physical.fields(source, table.getTableName()).stream().filter(f -> f.getOriginName() != null)
                        .map(f -> new Column(f.getOriginName(), Objects.toString(f.getFieldType(), f.getType()), f.getName()))
                        .toList());
    }

    private Map<String, TableMetadata> metadata(Long datasourceId, List<String> tables) {
        var source = metadataOperation("metadata_read_failed", () -> physical.datasource(datasourceId));
        var available = metadataOperation("metadata_read_failed", () -> physical.tables(datasourceId, source));
        Map<String, TableMetadata> result = new LinkedHashMap<>();
        for (String name : tables) {
            var table = available.get(name);
            var value = table == null ? null : metadataOperation("metadata_read_failed", () -> metadata(source, table));
            if (value != null && !value.fields().isEmpty()) result.put(name, value);
        }
        return result;
    }

    private void runRelations(Long datasourceId, List<String> selectedTables, AiBusinessTaskScene.Execution execution) {
        var snapshot = metadata(datasourceId, selectedTables);
        if (snapshot.size() != selectedTables.size()) {
            var missing = new ArrayList<MetadataDetail>();
            for (var name : selectedTables) {
                if (snapshot.containsKey(name)) continue;
                missing.add(new MetadataDetail(null, name, null, null, "metadata_unavailable"));
                execution.itemFailed(name, AiErrors.error("metadata_unavailable"));
            }
            // No relationship was generated. A missing input table is not a rejected suggestion.
            execution.write(() -> new Summary(0, 0, 0, "metadata_unavailable", null,
                    new MetadataResult(Kind.RELATION, 0, 0, 0, 0, 0, 0, List.of(), missing)));
            return;
        }
        var details = new TreeMap<Integer, MetadataDetail>();
        var candidates = generate(execution, AiDatasourceMetadataPrompts.RELATIONS, snapshot.values(), execution::preview, result -> {
            var rows = result.path("relations");
            if (!rows.isArray() || rows.size() > AiDatasourceMetadataPrompts.MAX_RELATIONS)
                throw AiErrors.error("metadata_parse_failed");
            var valid = new LinkedHashMap<Integer, Relation>();
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                int index = i + 1;
                String left = row.path("leftTable").textValue();
                String right = row.path("rightTable").textValue();
                var parsed = parseRelation(row, snapshot.get(left), snapshot.get(right));
                if (parsed.reason() != null) {
                    boolean known = snapshot.containsKey(left) && snapshot.containsKey(right);
                    details.put(index, new MetadataDetail(index, known ? left : null, known ? right : null, null, parsed.reason()));
                    execution.itemFailed(Integer.toString(index), AiErrors.error("metadata_invalid"));
                    continue;
                }
                valid.put(index, parsed.relation());
            }
            return valid;
        });
        int invalid = details.size();
        if (!candidates.isEmpty()) {
            // A failed schema recheck or a rolled-back write must keep the validation results.
            execution.write(() -> pendingRelations(candidates, details, invalid));
            var current = metadata(datasourceId, selectedTables);
            candidates.entrySet().removeIf(entry -> {
                var relation = entry.getValue();
                String left = relation.leftTable();
                String right = relation.rightTable();
                if (snapshot.get(left).equals(current.get(left)) && snapshot.get(right).equals(current.get(right))) return false;
                details.put(entry.getKey(), new MetadataDetail(entry.getKey(), left, right, null, "changed"));
                return true;
            });
        }
        int changed = details.size() - invalid;
        if (changed > 0 && !candidates.isEmpty()) {
            execution.write(() -> pendingRelations(candidates, details, invalid));
        }
        execution.write(() -> {
            var added = candidates.isEmpty() ? Set.<Integer>of() : metadataOperation("metadata_write_failed",
                    () -> relations.addSuggestions(datasourceId, candidates));
            candidates.forEach((index, relation) -> {
                if (!added.contains(index)) details.put(index,
                        new MetadataDetail(index, relation.leftTable(), relation.rightTable(), null, "duplicate"));
            });
            int duplicates = candidates.size() - added.size();
            var result = new MetadataResult(Kind.RELATION, added.size(), added.size(), 0, duplicates, changed, invalid,
                    List.of(), List.copyOf(details.values()));
            return new Summary(result.written(), result.skipped(), result.failed(), invalid == 0 ? null : "metadata_invalid", null, result);
        });
    }

    private static Summary pendingRelations(Map<Integer, Relation> candidates, Map<Integer, MetadataDetail> details, int invalid) {
        var pending = new TreeMap<>(details);
        candidates.forEach((index, relation) -> pending.put(index,
                new MetadataDetail(index, relation.leftTable(), relation.rightTable(), null, "unprocessed")));
        return new Summary(0, 0, invalid, null, null, new MetadataResult(Kind.RELATION,
                0, 0, 0, 0, details.size() - invalid, invalid, List.of(), List.copyOf(pending.values()), candidates.size()));
    }

    private record ParsedRelation(Relation relation, String reason) {
        ParsedRelation(String reason) { this(null, reason); }
    }

    private static ParsedRelation parseRelation(JsonNode row, TableMetadata left, TableMetadata right) {
        if (!row.isObject()) return new ParsedRelation("invalid_relation");
        if (left == null || right == null || left == right) return new ParsedRelation("invalid_table");
        if (!row.has("name") || unusable(row.get("name"), 255)
                || row.hasNonNull("description") && (!row.get("description").isTextual() || row.get("description").textValue().length() > 4000))
            return new ParsedRelation("invalid_relation");
        Cardinality cardinality;
        JoinType joinType;
        try {
            cardinality = Cardinality.valueOf(row.path("cardinality").asText());
            joinType = JoinType.valueOf(row.path("joinType").asText());
        } catch (IllegalArgumentException invalid) {
            return new ParsedRelation("invalid_relation");
        }
        var conditions = row.path("conditions");
        if (!conditions.isArray() || conditions.isEmpty() || conditions.size() > 100) return new ParsedRelation("invalid_condition");
        var leftNames = names(left);
        var rightNames = names(right);
        var pairs = new LinkedHashSet<Condition>();
        for (var value : conditions) {
            var pair = new Condition(value.path("leftField").textValue(), value.path("rightField").textValue());
            if (pair.leftField() == null || pair.rightField() == null || !pairs.add(pair)) return new ParsedRelation("invalid_condition");
            if (!leftNames.contains(pair.leftField()) || !rightNames.contains(pair.rightField())) return new ParsedRelation("invalid_field");
        }
        return new ParsedRelation(new Relation(null, row.path("name").textValue().strip(), left.name(), right.name(),
                List.copyOf(pairs), cardinality, joinType, row.path("description").textValue(), false, true, List.of()), null);
    }

    private static Set<String> names(TableMetadata table) {
        return table.fields().stream().map(Column::name).collect(Collectors.toSet());
    }

    private void runSemantics(Long datasourceId, List<String> selectedTables, AiBusinessTaskScene.Execution execution) {
        Summary summary = new Summary(0, 0, 0, null, null,
                new MetadataResult(Kind.SEMANTIC, 0, 0, 0, 0, 0, 0, selectedTables, List.of()));
        Map<String, TableSemantic> tables = metadataOperation("metadata_read_failed", () -> semantics.list(datasourceId)).tables().stream()
                .filter(t -> t.active() && t.available()).collect(Collectors.toMap(TableSemantic::tableName, t -> t));
        var progress = new LinkedHashMap<String, TableProgress>();
        selectedTables.forEach(name -> progress.put(name, new TableProgress(name, "QUEUED", null, null)));
        execution.tableProgress(List.copyOf(progress.values()));
        for (String name : selectedTables) {
            execution.check();
            progress.put(name, new TableProgress(name, "RUNNING", null, null));
            execution.tableProgress(List.copyOf(progress.values()));
            Summary previous = summary;
            List<MetadataDetail> issues = List.of();
            execution.onItemTimeout(() -> previous.failure(name, "execution_timeout", null, List.of()));
            try {
                var table = tables.get(name);
                if (table == null) throw AiErrors.error("metadata_unavailable");
                var snapshot = metadata(datasourceId, List.of(name)).get(name);
                if (snapshot == null) throw AiErrors.error("metadata_unavailable");
                var fields = metadataOperation("metadata_read_failed", () -> semantics.detail(datasourceId, table.id()))
                        .fields().stream()
                        .filter(field -> !field.confirmed())
                        .map(field -> new FieldTarget(field.fieldName(), true, true, true)).toList();
                boolean description = !table.confirmed();
                if (!description && fields.isEmpty()) {
                    summary = execution.write(() -> previous.noWrite(name, "confirmed", List.of()));
                    continue;
                }
                var input = new SemanticInput(snapshot, new TableTarget(description), fields);
                var answer = generate(execution, AiDatasourceMetadataPrompts.SEMANTICS, input, (analysis, text) -> {
                    progress.put(name, new TableProgress(name, "RUNNING", analysis, text));
                    execution.tableProgress(List.copyOf(progress.values()));
                }, result -> {
                    var validated = semanticAnswer(input, result);
                    if (!validated.issues().isEmpty()) execution.itemFailed(name, AiErrors.error("metadata_invalid"));
                    return validated;
                });
                issues = answer.issues();
                if (!issues.isEmpty()) {
                    execution.onItemTimeout(() -> previous.failure(name, "execution_timeout", null, answer.issues()));
                }
                execution.check();
                var current = metadata(datasourceId, List.of(name)).get(name);
                if (!snapshot.equals(current)) {
                    summary = execution.write(() -> previous.noWrite(name, "changed", answer.issues()));
                    continue;
                }
                summary = execution.write(() -> {
                    var applied = metadataOperation("metadata_write_failed",
                            () -> semantics.applySuggestion(datasourceId, table, answer.suggestion(), names(current)));
                    if (applied.tableChanged()) return previous.noWrite(name, "changed", answer.issues());
                    if (applied.written() == 0 && answer.issues().isEmpty()) {
                        boolean omitted = answer.suggestion().description() == null && answer.suggestion().fields().isEmpty();
                        String reason = applied.confirmed() ? "confirmed" : omitted ? "omitted" : "unchanged";
                        return previous.noWrite(name, reason, List.of());
                    }
                    return previous.table(applied.written(), answer.issues().isEmpty() ? null : "metadata_invalid", null, answer.issues());
                });
            } catch (RuntimeException failure) {
                execution.itemFailed(name, failure);
                LogUtil.error("AI datasource semantic item failed: datasourceId=" + datasourceId
                        + ", itemIndex=" + selectedTables.indexOf(name)
                        + ", errorCode=" + AiErrors.code(failure), failure);
                execution.check();
                var code = AiErrors.taskCode(failure);
                var failed = previous.failure(name, code, io.dataease.ai.support.AiFailureTrace.format(failure), issues);
                summary = execution.write(() -> failed);
                // A model send refused by the attempt's limit or deadline ends the run, including later tables.
                if (Set.of("step_limit", "model_idle_timeout", "execution_timeout").contains(summary.errorCode())
                        || summary.failed() == selectedTables.size()) throw failure;
            } finally {
                var current = progress.get(name);
                String status = summary == previous ? "FAILED" : summary.processed().getLast().status();
                progress.put(name, new TableProgress(name, status, current.summary(), current.preview()));
                execution.tableProgress(List.copyOf(progress.values()));
            }
        }
    }

    private record SemanticAnswer(SemanticSuggestion suggestion, List<MetadataDetail> issues) {}

    private static SemanticAnswer semanticAnswer(SemanticInput input, JsonNode answer) {
        var fields = answer.path("fields");
        if (!answer.isObject() || !fields.isArray() && !(fields.isMissingNode() && answer.has("description"))) {
            throw AiErrors.error("metadata_parse_failed");
        }
        String name = input.metadata().name();
        var issues = new ArrayList<MetadataDetail>();
        var description = input.table().description() ? answer.get("description") : null;
        if (unusable(description, 4000)) {
            issues.add(new MetadataDetail(null, name, null, null, "invalid_content"));
        }
        var physicalNames = names(input.metadata());
        var targets = input.fields().stream().map(FieldTarget::fieldName).collect(Collectors.toSet());
        var suggestions = new ArrayList<FieldSuggestion>();
        int index = 0;
        for (var field : fields) {
            index++;
            String key = field.path("fieldName").textValue();
            if (key == null || !physicalNames.contains(key)) {
                issues.add(new MetadataDetail(index, name, null, null, "invalid_field"));
                continue;
            }
            if (!targets.contains(key)) continue;
            var businessName = field.get("businessName");
            var meaning = field.get("description");
            var aliases = field.get("aliases");
            boolean invalidName = unusable(businessName, 255);
            boolean invalidMeaning = unusable(meaning, 4000);
            boolean invalidAliases = unusable(aliases, 1000);
            if (invalidName || invalidMeaning || invalidAliases) {
                issues.add(new MetadataDetail(index, name, null, key, "invalid_content"));
            }
            // Only a usable candidate can claim the field's first-suggestion slot.
            if ((businessName == null || invalidName) && (meaning == null || invalidMeaning)
                    && (aliases == null || invalidAliases)) continue;
            suggestions.add(new FieldSuggestion(key, field.path("businessName").textValue(),
                    field.path("description").textValue(), field.path("aliases").textValue()));
        }
        return new SemanticAnswer(new SemanticSuggestion(description == null ? null : description.textValue(),
                null, suggestions), issues);
    }

    private static boolean unusable(JsonNode value, int limit) {
        return value != null && (!value.isTextual() || value.textValue().isBlank() || value.textValue().strip().length() > limit);
    }

    private <T> T generate(AiBusinessTaskScene.Execution execution, String instructions, Object input,
                           java.util.function.BiConsumer<String, String> publish,
                           java.util.function.Function<JsonNode, T> validate) {
        String data;
        try {
            data = json.writeValueAsString(input);
        } catch (java.io.IOException invalid) {
            throw AiErrors.error("invalid");
        }
        var options = new OpenAiChatOptions();
        options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
        var prompt = new Prompt(List.of(new SystemMessage(instructions + """
                Add a top-level string "summary" first, briefly explaining the evidence for your suggestions
                in the user's language. Use only the supplied metadata. Do not include private reasoning.
                """), new UserMessage(data)), options);
        var preview = new MetadataPreview(json, publish, input instanceof SemanticInput);
        return execution.stream(prompt, preview, text -> {
            String output = text.strip();
            if (output.startsWith("```json") && output.endsWith("```")) {
                output = output.substring(7, output.length() - 3).strip();
            }
            try {
                JsonNode result = json.readerFor(JsonNode.class).with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readValue(output);
                if (result == null) throw AiErrors.error("metadata_parse_failed");
                return validate.apply(result);
            } catch (java.io.IOException invalid) {
                throw AiErrors.error("metadata_parse_failed");
            }
        });
    }

    private String version(CoreDatasource source) {
        return source.getType() + ":" + source.getUpdateTime();
    }

    private void checkPermission(AiAccess.Identity owner, Long id) {
        access.verify(owner, false);
        var request = new BusiPerCheckDTO(id, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE);
        if (owner.deployment().organizations()) {
            var auth = authorization.getIfAvailable();
            if (auth == null) throw AiErrors.error("forbidden");
            if (!physical.visible(id)) throw AiErrors.error("forbidden");
            try {
                auth.checkAuth(request);
            } catch (DEException denied) {
                var category = ErrorResponses.category(denied);
                if (category == null && denied.getCause() instanceof DEException cause) category = ErrorResponses.category(cause);
                if (category == ErrorCategory.FORBIDDEN) throw AiErrors.error("forbidden");
                throw denied;
            }
        } else if (!permissions.checkAuth(request)) {
            throw AiErrors.error("forbidden");
        }
    }

}
