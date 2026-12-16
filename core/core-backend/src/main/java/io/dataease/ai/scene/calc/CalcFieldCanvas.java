package io.dataease.ai.scene.calc;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.sql.AiSqlStaticValidator;
import io.dataease.datasource.provider.EngineProvider;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.extensions.datasource.utils.SqlUtil;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import java.nio.charset.StandardCharsets;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.SqlOutputFieldProof;
import io.dataease.api.dataset.dto.SqlOutputFields;
import io.dataease.api.dataset.union.*;
import io.dataease.extensions.datasource.dto.*;
import java.util.*;
import java.util.function.Predicate;
import net.sf.jsqlparser.parser.CCJSqlParserConstants;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.TokenMgrException;
import org.springframework.util.function.SingletonSupplier;

/** Rebuild executable table/column/join nodes from authorized physical metadata. */
final class CalcFieldCanvas {
    static final ObjectMapper JSON = new ObjectMapper();
    final Map<Long, CalcFieldAccess.Column> columns = new HashMap<>();
    final Map<Long, DatasetTableFieldDTO> physical = new HashMap<>();
    private final Map<Long, SqlOutputFields.Column> sqlOutputColumns = new HashMap<>();
    final Map<Long, DatasetTableDTO> tables = new LinkedHashMap<>();
    final Map<Long, AiDatasourceTools.TableFields> physicalTables = new HashMap<>();
    private final AiSqlStaticValidator sqlValidator;
    private final String dialect;
    private final AiDatasourceTools metadata;
    private final SqlOutputFieldProof sqlOutputProof;
    boolean hasDraftSql;
    boolean requiresManualValidation;
    private final AiDatasourceTools.Scope scope;
    private final boolean directElasticsearch;
    final Map<String, AiDatasourceTools.Scope> sources = new LinkedHashMap<>();
    private final Set<String> importedSources = new HashSet<>();

    CalcFieldCanvas(AiDatasourceTools metadata, AiDatasourceTools.Datasource resource, boolean isCross,
                    AiSqlStaticValidator sqlValidator, String dialect, SqlOutputFieldProof sqlOutputProof) {
        this.metadata = metadata;
        this.sqlOutputProof = sqlOutputProof;
        this.sqlValidator = sqlValidator;
        this.scope = registerSource(resource, isCross);
        this.directElasticsearch = !isCross && "es".equalsIgnoreCase(resource.type());
        this.dialect = dialect;
        sources.put(scope.resourceId(), scope);
    }

    private AiDatasourceTools.Scope registerSource(AiDatasourceTools.Datasource resource, boolean isCross) {
        if (DatasourceConfiguration.usesDeEngine(resource.type())) importedSources.add(resource.id());
        return AiDatasourceTools.Scope.editor(resource.id(), resource.revision(), isCross);
    }

    private final Map<Long, UnionDTO> savedSql = new HashMap<>();

    private void indexSaved(UnionDTO node) {
        if ("sql".equalsIgnoreCase(node.getCurrentDs().getType())) savedSql.put(node.getCurrentDs().getId(), node);
        if (node.getChildrenDs() != null) node.getChildrenDs().forEach(this::indexSaved);
    }

    void rebuild(DatasetGroupInfoDTO draft, DatasetGroupInfoDTO saved, Map<Long, SqlOutputFields.Evidence> sqlOutputEvidence) {
        if (saved != null) saved.getUnion().forEach(this::indexSaved);
        if (draft.getUnion() == null || draft.getUnion().size() != 1) throw AiErrors.error("calc_canvas_manual");
        node(draft.getUnion().getFirst(), null, 0, sqlOutputEvidence == null ? Collections.emptyMap() : sqlOutputEvidence);
        if (physical.values().stream().noneMatch(DatasetTableFieldDTO::getChecked)) throw AiErrors.error("calc_fields_invalid");
        draft.setSortFields(null);
    }

    private void node(UnionDTO node, JoinColumns parent, int depth, Map<Long, SqlOutputFields.Evidence> sqlOutputEvidence) {
        if (node == null || depth > 8 || tables.size() >= 16) throw AiErrors.error("input_limit");
        var table = node.getCurrentDs();
        if (table == null || table.getId() == null) throw AiErrors.error("calc_table_invalid");
        boolean sql = "sql".equalsIgnoreCase(table.getType());
        boolean db = "db".equalsIgnoreCase(table.getType());
        // EsProvider lists physical indices as "es". Native ES SQL supports a single index pattern.
        boolean index = directElasticsearch && (db || "es".equalsIgnoreCase(table.getType()))
                && parent == null && (node.getChildrenDs() == null || node.getChildrenDs().isEmpty());
        String id = String.valueOf(table.getDatasourceId());
        if ((parent == null || !scope.isCross()) && !scope.resourceId().equals(id)) throw AiErrors.error("scope_changed");
        var source = sources.computeIfAbsent(id, key -> registerSource(metadata.resolve(key), true));
        // API and file listings omit the node type, including in saved canvases.
        // Preserve that type for the preview compiler's imported-table ownership check.
        boolean imported = (table.getType() == null || db) && importedSources.contains(id);
        if (!sql && !index && !db && !imported) throw AiErrors.error("calc_canvas_manual");
        var fields = node.getCurrentDsFields();
        if (fields == null) throw AiErrors.error("calc_fields_invalid");
        if (fields.size() > 256) throw AiErrors.error("calc_field_limit");
        String name = table.getTableName();
        Set<String> allowed = new HashSet<>();
        Predicate<String> joinable = allowed::contains;
        Map<Long,String> savedColumns = new HashMap<>();
        UnionDTO unchangedSql = null;
        Map<String, SqlOutputFields.Column> verifiedOutput = Map.of();
        if (sql) {
            var stored = savedSql.get(table.getId());
            try {
                var info = JSON.readTree(table.getInfo());
                if (info == null || !info.path("sql").isTextual() || !info.path("table").isTextual()) throw AiErrors.error("calc_sql_manual");
                String query = new String(Base64.getDecoder().decode(info.path("sql").asText()), StandardCharsets.UTF_8);
                if (!SqlUtil.isSingleReadQuery(query)) throw AiErrors.error("calc_sql_manual");
                var original = stored == null ? null : stored.getCurrentDs();
                if (original != null && !Objects.equals(original.getDatasourceId(), table.getDatasourceId())) throw AiErrors.error("scope_changed");
                if (original != null && info.equals(JSON.readTree(original.getInfo()))
                        && Objects.equals(table.getSqlVariableDetails(), original.getSqlVariableDetails())) {
                    checkSavedCalls(query);
                    name = original.getTableName();
                    table.setTableName(name);
                    unchangedSql = stored;
                    if (stored.getCurrentDsFields() == null) throw AiErrors.error("calc_fields_invalid");
                    for (var field : stored.getCurrentDsFields()) savedColumns.put(field.getId(), field.getOriginName());
                    // Only a newly selected ON column needs fresh evidence. Never add it to the formula outputs.
                    var extraKeys = SingletonSupplier.of(() -> {
                        var projection = projection(query, table, source);
                        if (projection != null) return projection.outputs();
                        var evidence = sqlOutputEvidence.get(table.getId());
                        if (evidence == null) throw AiErrors.error("calc_join_invalid");
                        return verifyOutput(table, source, evidence).keySet();
                    });
                    joinable = joinable.or(column -> extraKeys.obtain().contains(column));
                } else {
                    hasDraftSql = true;
                    var projection = projection(query, table, source);
                    if (projection == null) {
                        verifiedOutput = verifyOutput(table, source, sqlOutputEvidence.get(table.getId()));
                        allowed.addAll(verifiedOutput.keySet());
                    } else {
                        allowed.addAll(projection.outputs());
                        table.setSqlVariableDetails(null);
                        table.setInfo(JSON.writeValueAsString(Map.of("table", info.path("table").asText(), "sql",
                                Base64.getEncoder().encodeToString(projection.sql().getBytes(StandardCharsets.UTF_8)))));
                    }
                }
            } catch (java.io.IOException | IllegalArgumentException invalid) { throw AiErrors.error("calc_sql_manual"); }
        } else {
            if (!nodeIdentifier(name, index, imported) || table.getInfo() == null) throw AiErrors.error("calc_table_invalid");
            try {
                var info = JSON.readTree(table.getInfo());
                if (info == null || !name.equals(info.path("table").asText())
                        || imported && !info.path("sql").asText("").isEmpty()) throw AiErrors.error("calc_table_invalid");
                table.setInfo(JSON.writeValueAsString(Map.of("table", name)));
            } catch (java.io.IOException failure) { throw AiErrors.error("calc_table_invalid"); }
            table.setSqlVariableDetails(null);
            var structure = metadata.fields(source, name, true);
            physicalTables.put(table.getId(), structure);
            for (var field : structure.fields()) allowed.add(field.name());
        }
        if (name == null || tables.putIfAbsent(table.getId(), table) != null) throw AiErrors.error("calc_table_invalid");
        var local = new LinkedHashMap<Long, DatasetTableFieldDTO>();
        for (var f : fields) {
            if (f == null || f.getId() == null || !Objects.equals(f.getExtField(), 0)
                    || !(sql ? sqlOutputName(f.getOriginName()) : nodeIdentifier(f.getOriginName(), index, imported))
                    || !Objects.equals(table.getId(), f.getDatasetTableId())
                    || (f.getDatasourceId() != null && !Objects.equals(table.getDatasourceId(), f.getDatasourceId()))
                    || f.getChecked() == null || physical.putIfAbsent(f.getId(), f) != null) throw AiErrors.error("calc_fields_invalid");
            if (!allowed.contains(f.getOriginName()) && !Objects.equals(savedColumns.get(f.getId()), f.getOriginName()))
                throw AiErrors.error(verifiedOutput.isEmpty() ? "calc_fields_invalid" : "calc_sql_manual");
            // Saved output columns may inherit the datasource from their canvas node.
            f.setDatasourceId(table.getDatasourceId());
            columns.put(f.getId(), new CalcFieldAccess.Column(table, f));
            local.put(f.getId(), f);
            var output = verifiedOutput.get(f.getOriginName());
            if (output != null) sqlOutputColumns.put(f.getId(), output);
            restoreOutputType(f);
            clearAliases(f);
        }
        // Only the unchanged saved query can reuse its recorded join keys. These
        // names must never relax the output field ID checks above.
        if (unchangedSql != null) {
            allowed.addAll(savedColumns.values());
            addSavedKeys(allowed, unchangedSql.getUnionToParent(), false);
            if (unchangedSql.getChildrenDs() != null)
                for (var child : unchangedSql.getChildrenDs()) addSavedKeys(allowed, child.getUnionToParent(), true);
        }
        var current = new JoinColumns(table, local, joinable, imported);
        if (parent != null) {
            var join = node.getUnionToParent();
            if (join == null || join.getUnionType() == null || !Set.of("1:1", "1:N", "N:1", "inner", "left", "right", "full").contains(join.getUnionType())
                    || join.getUnionFields() == null || join.getUnionFields().isEmpty() || join.getUnionFields().size() > 16)
                throw AiErrors.error("calc_join_invalid");
            for (var key : join.getUnionFields()) {
                if (key == null || key.getParentField() == null || key.getCurrentField() == null) throw AiErrors.error("calc_join_invalid");
                key.setParentField(parent.resolve(key.getParentField()));
                key.setCurrentField(current.resolve(key.getCurrentField()));
            }
        }
        if (node.getChildrenDs() == null) node.setChildrenDs(List.of());
        for (var child : node.getChildrenDs()) node(child, current, depth + 1, sqlOutputEvidence);
        // Proofs bind the editor's exact info string. Restore the saved representation after checking both sides.
        if (unchangedSql != null) table.setInfo(unchangedSql.getCurrentDs().getInfo());
    }

    // Unchanged saved SQL runs verbatim. Inspect call names without restricting it to the projection parser's dialects.
    private void checkSavedCalls(String query) {
        if (query.indexOf('(') < 0) return;
        var parser = CCJSqlParserUtil.newParser(query);
        try {
            for (var token = parser.getNextToken(); token.kind != CCJSqlParserConstants.EOF; token = parser.getNextToken()) {
                if (!"(".equals(parser.getToken(1).image)) continue;
                String name = token.kind == CCJSqlParserConstants.S_QUOTED_IDENTIFIER
                        ? token.image.substring(1, token.image.length() - 1) : token.image;
                if (CalcFieldValidator.isDangerousFunction(name)) throw AiErrors.error("calc_sql_manual");
            }
        } catch (TokenMgrException unsupported) {
            requiresManualValidation = true;
        }
    }

    private AiSqlStaticValidator.ColumnProjection projection(String query, DatasetTableDTO table, AiDatasourceTools.Scope source) {
        var params = table.getSqlVariableDetails();
        if (params != null && !params.isBlank() && !"[]".equals(params.trim())) return null;
        return sqlValidator.columnProjection(query, dialect,
                physicalTable -> metadata.hasPhysicalTable(source, physicalTable)
                        ? metadata.fields(source, physicalTable, true).fields().stream().map(AiDatasourceTools.Field::name).toList()
                        : null, System.currentTimeMillis() + 10_000);
    }

    private Map<String, SqlOutputFields.Column> verifyOutput(DatasetTableDTO table, AiDatasourceTools.Scope source,
                                                            SqlOutputFields.Evidence evidence) {
        var columns = sqlOutputProof.verify(table, scope.isCross(), metadata.authorize(source), evidence);
        requiresManualValidation = true;
        return columns;
    }

    private static void addSavedKeys(Set<String> names, UnionParamDTO join, boolean parent) {
        if (join == null || join.getUnionFields() == null) return;
        for (var pair : join.getUnionFields()) {
            var field = parent ? pair.getParentField() : pair.getCurrentField();
            if (field != null && Objects.equals(field.getExtField(), 0)) names.add(field.getOriginName());
        }
    }

    private record JoinColumns(DatasetTableDTO table, Map<Long, DatasetTableFieldDTO> outputs,
                               Predicate<String> joinable, boolean imported) {
        DatasetTableFieldDTO resolve(DatasetTableFieldDTO key) {
            var output = outputs.get(key.getId());
            String name = key.getOriginName();
            if ((key.getDatasetTableId() != null && !table.getId().equals(key.getDatasetTableId()))
                    || (key.getDatasourceId() != null && !table.getDatasourceId().equals(key.getDatasourceId())))
                throw AiErrors.error("calc_join_invalid");
            if (output != null) {
                if (name != null && !name.equals(output.getOriginName())) throw AiErrors.error("calc_join_invalid");
                return output;
            }
            // The editor assigns IDs only to output fields. Rebuild an ON-only key from
            // this table's metadata without making it available to formulas or the model.
            if (!Objects.equals(key.getExtField(), 0) || !nodeIdentifier(name, false, imported) || !joinable.test(name))
                throw AiErrors.error("calc_join_invalid");
            var field = new DatasetTableFieldDTO();
            field.setDatasetTableId(table.getId());
            field.setDatasourceId(table.getDatasourceId());
            field.setOriginName(name);
            field.setExtField(0);
            field.setChecked(false);
            return field;
        }
    }

    void restoreOutputType(DatasetTableFieldDTO field) {
        var output = sqlOutputColumns.get(field.getId());
        if (output != null) {
            field.setType(output.type());
            field.setDeExtractType(output.extractedType());
        }
    }

    static void clearAliases(DatasetTableFieldDTO f) {
        f.setDataeaseName(null);
        f.setFieldShortName(null);
        f.setDbFieldName(null);
        if (f.getDateFormat() != null && !f.getDateFormat().matches("[a-zA-Z0-9 :/._%-]{0,64}"))
            throw AiErrors.error("calc_date_format_invalid");
    }

    static boolean identifier(String value) {
        return value != null && value.matches("[\\p{L}\\p{N}_ $-]{1,128}");
    }

    // SQL output labels can include units. They must still match the verified or saved output exactly.
    private static boolean sqlOutputName(String value) {
        return value != null && value.matches("[\\p{L}\\p{N}_ $()（）-]{1,128}");
    }

    private static boolean nodeIdentifier(String value, boolean esIndex, boolean imported) {
        if (imported) return EngineProvider.isValidIdentifier(value);
        return esIndex ? value != null && value.matches("[\\p{L}\\p{N}_ $.@-]{1,128}") : identifier(value);
    }

    static String json(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (java.io.IOException failure) { throw AiErrors.error("invalid"); }
    }

    static DatasetGroupInfoDTO copy(String json) {
        try { return JSON.readValue(json, DatasetGroupInfoDTO.class); }
        catch (java.io.IOException failure) { throw AiErrors.error("invalid"); }
    }
}
