package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.CalcFieldCorrectionBatchRegression.ProjectionResult;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.scene.calc.AiCalcFieldScene;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.scene.calc.CalcFieldAccess;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.ai.tool.datasource.SqlOutputFieldProof;
import io.dataease.api.ds.DatasourceSemanticApi.*;
import io.dataease.datasource.manage.DatasourceSemanticManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.dataset.api.ColumnPermissionsApi;
import io.dataease.api.permissions.dataset.api.RowPermissionsApi;
import io.dataease.extensions.view.dto.ColumnPermissionItem;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.manage.DatasetTableFieldManage;
import io.dataease.dataset.manage.PermissionManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.utils.SpringContextUtil;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.resource.RootFolderCreatePermissionManage;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.exception.ErrorResponses;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Controlled model + actual editor conversation. Replace only the external business adapters. */
final class CalcFieldRegression {
    record TextCalculation(String mode, String column, String field, String name, String question, String formula) {
        String bound() { return formula.replace("[" + field + "]", "[102]"); }
        String reference() { return "[" + name + "]"; }
    }
    private static final List<TextCalculation> TEXT_CALCULATIONS = List.of(
            new TextCalculation("calc-phone-", "PHONE", "手机号", "脱敏手机号", "手机号需要脱敏",
                    "CONCAT(LEFT([手机号], 3), '****', RIGHT([手机号], 4))"),
            new TextCalculation("calc-label-", "TICKET_CODE", "工单代码", "工单标签", "整理工单代码并加上标签前缀",
                    "CONCAT('工单''s-', UPPER(SUBSTRING(TRIM([工单代码]), 1, 2)), '-', LOWER(TRIM([工单代码])))")
    );
    private static final Map<String, String> DATE_TIME_FORMATS = Map.of(
            "calc-format-to-char", "TO_CHAR([created_at], 'YYYY-MM-DD HH24:MI:SS')",
            "calc-format-cast", "CONCAT(CAST([created_at] AS DATE), ' ', CAST([created_at] AS TIME))");
    private static final String SCALAR_FORMULA = "DATE_FORMAT([Price], '%Y')";
    private static final String CONCAT_FORMULA = "CONCAT([Price], ' ', 'USD')";
    private static final String CORRECTED_CONCAT = "CONCAT([Price], ' USD')";
    private static final String LIKE_FORMULA = "case  when CAST([Amount #302] AS CHAR) LIKE '1%' then [Amount #302]*[Rate] else 0 end";
    private static final String BOUND_LIKE_FORMULA = "case  when CAST([302] AS CHAR) LIKE '1%' then [302]*[params_9210000000000000003] else 0 end";

    static TextCalculation textCalculation(String mode) {
        return TEXT_CALCULATIONS.stream().filter(example -> mode.startsWith(example.mode())).findFirst().orElse(null);
    }
    final AtomicBoolean writable = new AtomicBoolean(true);
    final AtomicInteger previews = new AtomicInteger();
    private final AtomicInteger legacyPreviews = new AtomicInteger();
    private CountDownLatch previewStarted;
    private CountDownLatch previewRelease;
    private final CountDownLatch awaitingHistoryStop = new CountDownLatch(1);
    private final CountDownLatch releaseHistoryReply = new CountDownLatch(1);
    volatile String connector = "mysql";
    private final XpackPluginsDatasourceVO ordersPlugin = new XpackPluginsDatasourceVO();
    private static final String PLUGIN_DATE = "按年、月份分别分组；MONTH(date_column) 提取月份，返回 1 至 12。";
    private volatile String pluginDate = PLUGIN_DATE;
    volatile String previewMode = "";
    private CountDownLatch datasetRead;
    private CountDownLatch releaseRead;
    private DatasetGroupInfoDTO savedDataset;
    private final Map<String, Object> licensedBeans = new HashMap<>();
    private boolean licensed;
    private String columnPolicy = "";
    private final String formula = "[Price] * 2";

    volatile String engineType = "mysql";
    volatile long engineRevision = 1;

    io.dataease.datasource.manage.EngineManage engine() {
        return new io.dataease.datasource.manage.EngineManage() {
            @Override public io.dataease.dao.auto.entity.CoreDatasource deEngine() {
                var engine = new io.dataease.dao.auto.entity.CoreDatasource();
                engine.setId(91L);
                engine.setType(engineType);
                engine.setUpdateTime(engineRevision);
                engine.setName("fixture-private-engine");
                engine.setConfiguration("fixture-private-configuration");
                return engine;
            }
        };
    }

    AiCalcFieldScene scene(AiDatasourceTools metadata, AiQueryDialect registeredDialects) {
        return scene(metadata, registeredDialects, null);
    }

    AiCalcFieldScene scene(AiDatasourceTools metadata, AiQueryDialect registeredDialects, SqlOutputFieldProof sqlOutputProof) {
        var identity = new AiAccess(null, null) {
            @Override public Identity capture() {
                return new Identity(1L, null, null, new AiDeploymentMode.State(licensed ? AiDeploymentMode.Mode.LICENSED : AiDeploymentMode.Mode.COMMUNITY, "fixture"));
            }
            @Override public void verify(Identity identity, boolean configuration) { }
        };
        var destinations = new RootFolderCreatePermissionManage() {
            @Override public void check(Long pid, BusiResourceEnum resource) {
                if (!writable.get() || !Objects.equals(pid, 0L) || resource != BusiResourceEnum.DATASET)
                    throw AiErrors.error("forbidden");
            }
        };
        var groups = new DatasetGroupManage(null) {
            @Override public List<BusiNodeVO> tree(BusiNodeRequest request) {
                if ("tree-unavailable".equals(columnPolicy)) throw new IllegalStateException("private-tree");
                var node = new BusiNodeVO();
                node.setLeaf(true); node.setId(42L);
                return List.of(node);
            }
            @Override public DatasetGroupInfoDTO getForCount(Long id) {
                if (datasetRead != null) {
                    datasetRead.countDown();
                    try { if (!releaseRead.await(5, TimeUnit.SECONDS)) throw new AssertionError("blocked opening never released"); }
                    catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
                }
                if (savedDataset != null) return savedDataset;
                var saved = new DatasetGroupInfoDTO();
                saved.setId(42L); saved.setNodeType("dataset"); saved.setLastUpdateTime(99L);
                saved.setAllFields(List.of()); saved.setUnion(List.of());
                return saved;
            }
        };
        var permissions = new CorePermissionManage() {
            @Override public boolean checkAuth(BusiPerCheckDTO request) {
                return writable.get() && Objects.equals(request.getId(), 42L)
                        && request.getAuthEnum() == AuthEnum.MANAGE && request.getBusiEnum() == BusiResourceEnum.DATASET;
            }
        };
        var fields = new DatasetTableFieldManage(null) {
            @Override public List<DatasetTableFieldDTO> selectByFieldIds(List<Long> ids) { return List.of(); }
        };
        var plugins = new org.springframework.beans.factory.support.StaticListableBeanFactory(licensedBeans);
        var policies = new PermissionManage() {
            @Override public List<io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO> getRowPermissionsTree(Long id, Long user) {
                if (!"row".equals(columnPolicy)) return List.of();
                var item = new io.dataease.extensions.view.dto.DatasetRowPermissionsTreeItem();
                item.setFieldId(102L);
                item.setField(savedDataset.getAllFields().getFirst());
                var tree = new io.dataease.extensions.view.dto.DatasetRowPermissionsTreeObj();
                tree.setItems(List.of(item));
                var rule = new io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO();
                rule.setTree(tree);
                return List.of(rule);
            }
            @Override public List<DatasetTableFieldDTO> filterColumnPermissions(List<DatasetTableFieldDTO> fields,
                    Map<String, ColumnPermissionItem> masked, Long dataset, Long actor) {
                if ("columns-unavailable".equals(columnPolicy)) throw new IllegalStateException("private-columns");
                if ("hidden-both".equals(columnPolicy)) return fields.stream().filter(f -> !Set.of(102L, 302L).contains(f.getId())).toList();
                if ("hidden".equals(columnPolicy)) return fields.stream().filter(f -> !Objects.equals(f.getId(), 102L)).toList();
                if ("masked".equals(columnPolicy) && fields.stream().anyMatch(f -> "saved_price".equals(f.getDataeaseName())))
                    masked.put("saved_price", new ColumnPermissionItem());
                return fields;
            }
        };
        var access = new CalcFieldAccess(identity, plugins.getBeanProvider(InteractiveAuthApi.class),
                plugins.getBeanProvider(ColumnPermissionsApi.class), plugins.getBeanProvider(RowPermissionsApi.class),
                permissions, destinations, groups, fields, policies);
        var preview = new DatasetDataManage() {
            @Override public String previewCalcField(DatasetGroupInfoDTO draft, long fieldId, long deadline) throws Exception {
                if ("calc-projection".equals(previewMode)) return previewProjection(draft, fieldId, deadline, policies);
                if ("calc-unsafe-sibling".equals(previewMode)) throw new AssertionError("Unsafe sibling reached preview");
                String value = draft.getAllFields().stream().filter(f -> f.getId() == fieldId).findFirst().orElseThrow().getOriginName();
                if ("missing-verdict".equals(previewMode)) return null;
                if ("calc-scalar-function".equals(previewMode) || "calc-scalar-function-zero".equals(previewMode)) {
                    String expected = "calc-scalar-function-zero".equals(previewMode)
                            ? "IFNULL([102], RAND())" : SCALAR_FORMULA.replace("[Price]", "[102]");
                    if (!expected.equals(value)) throw new AssertionError(value);
                    previews.incrementAndGet();
                    return "DETAIL_PASS";
                }
                if ("current-formula".equals(previewMode)) {
                    if (!"[102] + 77".equals(value)) throw new AssertionError("Provider received an earlier expression: " + value);
                    previews.incrementAndGet();
                    return "NO_PREVIEW_ROWS";
                }
                if ("editor-compaction".equals(previewMode)) {
                    if ("[102] + 77".equals(value)) return "NO_PREVIEW_ROWS";
                    if (!"[102] * 2".equals(value)) throw new AssertionError("Unexpected bound browser formula " + value);
                    return "DETAIL_PASS";
                }
                if ("interrupted-suggestions".equals(previewMode)) {
                    if (!Set.of("[102] * 2", "[102] * 3").contains(value) || deadline <= System.currentTimeMillis())
                        throw new AssertionError("Expected the selected bound proposal in the original dataset");
                    return "DETAIL_PASS";
                }
                if ("calc-column-policy".equals(previewMode)) {
                    if (!columnPolicy.isEmpty()) throw new AssertionError("Restricted field reached the provider");
                    return "DETAIL_PASS";
                }
                if (previewMode.equals("calc-draft-siblings")) {
                    if (!"[405] + [402]".equals(value) || draft.getAllFields().size() != 7)
                        throw new AssertionError("Preview must bind both unsaved calculations and retain the complete draft");
                    return "DETAIL_PASS";
                }
                var text = textCalculation(previewMode);
                if (text != null) {
                    var calculated = draft.getAllFields().stream().filter(f -> f.getId() == 301L).findFirst().orElseThrow();
                    if (!text.bound().equals(calculated.getOriginName()) || !Objects.equals(0, calculated.getDeType())
                            || !(fieldId == 301L || fieldId == 302L && value.equals("[301]")))
                        throw new AssertionError("Text formula did not reach preview with its type and field bindings: " + text.name());
                    return "DETAIL_PASS";
                }
                String dateTimeFormat = DATE_TIME_FORMATS.get(previewMode);
                if (dateTimeFormat != null) {
                    if (!"pg".equals(connector) || draft.getIsCross() || fieldId != 301L
                            || !dateTimeFormat.replace("[created_at]", "[102]").equals(value)
                            || draft.getAllFields().getLast().getDeType() != 0)
                        throw new AssertionError("Expected a bound PostgreSQL date and time preview: " + value);
                    return "DETAIL_PASS";
                }
                if ("calc-draft-output".equals(previewMode)) {
                    var node = draft.getUnion().getFirst();
                    var table = node.getCurrentDs();
                    var info = JSON.readTree(table.getInfo());
                    String query = new String(Base64.getDecoder().decode(info.get("sql").asText()), java.nio.charset.StandardCharsets.UTF_8);
                    if (!draftSql().equals(query) || !draftVariables().equals(table.getSqlVariableDetails())
                            || fieldId != 301L || deadline <= System.currentTimeMillis())
                        throw new AssertionError("Preview must retain the signed SQL and its parameters");
                    if (draft.getId() != null && !"join_code".equals(node.getChildrenDs().getFirst().getUnionToParent()
                            .getUnionFields().getFirst().getParentField().getOriginName()))
                        throw new AssertionError("Preview lost the signed join key");
                    if ("COALESCE(raw_price, 0)".equals(value)) return "INVALID";
                    if (!"[102] * 2".equals(value)) throw new AssertionError("Wrong bound price: " + value);
                    previews.incrementAndGet();
                    return draft.getAllFields().stream().anyMatch(f -> f.getId() == 302L) ? "DATASET_PREVIEW_FAILED" : "DETAIL_PASS";
                }
                if ("calc-saved-sql".equals(previewMode)) {
                    if ("pg".equals(connector)) {
                        var info = JSON.readTree(draft.getUnion().getFirst().getCurrentDs().getInfo());
                        String query = new String(Base64.getDecoder().decode(info.get("sql").asText()), java.nio.charset.StandardCharsets.UTF_8);
                        if (!"SELECT \"ID\" AS \"amount\" FROM \"AI_PROBE\"".equals(query))
                            throw new AssertionError("Wrong identifiers in the PostgreSQL preview: " + query);
                    }
                    if (!draft.getUnion().getFirst().getCurrentDs().getInfo().contains("sql") || !Set.of("[102] * 2", "[103] * 2").contains(value))
                        throw new AssertionError("Saved SQL preview lost the query or its bound field");
                    return "DETAIL_PASS";
                }
                if (previewMode.startsWith("calc-unit-")) {
                    String expected = switch (previewMode) {
                        case "calc-unit-cents" -> "[102] / 100 * [params_9210000000000000003]";
                        case "calc-unit-yuan" -> "[102] * [params_9210000000000000003]";
                        case "calc-unit-converted" -> "[302] * [params_9210000000000000003]";
                        case "calc-unit-literal" -> "[303] * [params_9210000000000000003]";
                        case "calc-unit-like" -> BOUND_LIKE_FORMULA;
                        default -> throw new AssertionError("Ambiguous proposal reached preview");
                    };
                    if (!value.equals(expected) || draft.getAllFields().size() != 4)
                        throw new AssertionError("Unexpected bound preview " + value);
                    return "DETAIL_PASS";
                }
                if (Set.of("calc-stop", "calc-revoke").contains(previewMode)) {
                    previewStarted.countDown();
                    previewRelease.await(5, TimeUnit.SECONDS);
                    throw new java.sql.SQLException("private-driver-value", "22012");
                }
                if (previewMode.equals("calc-join-only")) {
                    var child = draft.getUnion().getFirst().getChildrenDs().getFirst();
                    var pair = child.getUnionToParent().getUnionFields().getFirst();
                    if (!"[102] * 2".equals(value) || !child.getCurrentDsFields().isEmpty()
                            || !"ID".equals(pair.getParentField().getOriginName())
                            || !"SECOND_ID".equals(pair.getCurrentField().getOriginName())
                            || !Objects.equals(pair.getCurrentField().getExtField(), 0) || draft.getAllFields().size() != 2)
                        throw new AssertionError("The preview needs the join but must not project its unselected key");
                    return "DETAIL_PASS";
                }
                if (previewMode.equals("calc-join")) {
                    if (!draft.getIsCross() || !value.equals("[103] + [102]")
                            || draft.getUnion().getFirst().getChildrenDs().getFirst().getCurrentDs().getDatasourceId() != 12L)
                        throw new AssertionError("wrong second source or field binding");
                    return "DETAIL_PASS";
                }
                if ("calc-legacy".equals(previewMode)) {
                    legacyPreviews.incrementAndGet();
                    if (!"orders-plugin".equals(connector) || draft.getIsCross() || fieldId != 301L)
                        throw new AssertionError("Expected a bound preview for the registered legacy plugin");
                    if ("ABS([102])".equals(value))
                        throw new java.sql.SQLException("jdbc:legacy://private-driver-value", "42883");
                    if ("1".equals(value) || "EXTRACT(MONTH FROM [102])".equals(value)) return "DETAIL_PASS";
                    throw new AssertionError("Unexpected legacy plugin preview: " + value);
                }
                if ("pg-state-auth".equals(previewMode)) throw new java.sql.SQLInvalidAuthorizationSpecException();
                if ("pg-state-timeout".equals(previewMode)) throw new java.sql.SQLTimeoutException();
                if ("pg-state-nested".equals(previewMode))
                    throw new java.sql.SQLException("private-driver-value", "08001", new java.sql.SQLException("denied", "42501"));
                if (previewMode.startsWith("pg-state-"))
                    throw new java.sql.SQLException("password=private-driver-value", previewMode.substring("pg-state-".length()));
                if ("calc-pg".equals(previewMode)) {
                    if ("ABS([102])".equals(value)) throw new java.sql.SQLException("private-driver-value", "42883");
                    if ("1".equals(value)) return "DETAIL_PASS";
                }
                if ("calc-date-override".equals(previewMode)) {
                    String month = "pg".equals(ordersPlugin.getAiSqlBaseDialect()) ? "MONTH([102])" : "EXTRACT(MONTH FROM [102])";
                    if (!(month + " + [302]").equals(value) || draft.getAllFields().stream().noneMatch(f ->
                            f.getId() == 302L && month.equals(f.getOriginName()))) throw new AssertionError("Lost month binding: " + value);
                    return "DETAIL_PASS";
                }
                if ("calc-provider-month".equals(previewMode)) {
                    boolean postgres = "pg".equals(connector);
                    String sibling = postgres ? "EXTRACT(MONTH FROM [102])" : "MONTH([102])";
                    if (draft.getAllFields().stream().noneMatch(f -> f.getId() == 302L && sibling.equals(f.getOriginName())))
                        throw new AssertionError("The Provider must receive the authorized sibling unchanged");
                    if (postgres && "1".equals(value)) return "DETAIL_PASS";
                    if (!"MONTH([102]) + [302]".equals(value) || deadline <= System.currentTimeMillis())
                        throw new AssertionError("Wrong bound month expression: " + value);
                    if (postgres) throw new java.sql.SQLException("private-driver-value", "42883");
                    return "DETAIL_PASS";
                }
                if (Set.of("calc-mysql", "calc-calcite", "calc-pg", "calc-plugin").contains(previewMode)) {
                    boolean extract = previewMode.equals("calc-calcite") || previewMode.equals("calc-pg");
                    String expected = extract ? "EXTRACT(MONTH FROM [102])" : "MONTH([102])";
                    if (draft.getIsCross() != (previewMode.equals("calc-calcite") && !"orders-plugin".equals(connector)) || !expected.equals(value)) throw new AssertionError("preview dialect " + value);
                    return "DETAIL_PASS";
                }
                if (previewMode.startsWith("calc-epoch-")) {
                    String expected = previewMode.endsWith("seconds") ? "FROM_UNIXTIME([102])" : "FROM_UNIXTIME([102] / 1000)";
                    if (draft.getIsCross() || !expected.equals(value)) throw new AssertionError("Wrong timestamp preview: " + value);
                    return "DETAIL_PASS";
                }
                if ("calc-comment".equals(previewMode)) throw new AssertionError("Comment reached preview");
                if ("calc-sibling".equals(previewMode)
                        && draft.getAllFields().stream().anyMatch(f -> Objects.equals(f.getId(), 302L)))
                    throw new java.sql.SQLException("Division by zero", "22012");
                if ("calc-outage".equals(previewMode)) throw new java.sql.SQLException("private-driver-value", "08006");
                if (previewMode.startsWith("calc-concat-")) {
                    if ("1".equals(value)) {
                        if ("calc-concat-control".equals(previewMode)) throw new java.sql.SQLException("Division by zero", "22012");
                        return "DETAIL_PASS";
                    }
                    if (CONCAT_FORMULA.replace("[Price]", "[102]").equals(value))
                        throw new java.sql.SQLException("line 1:5: error building [CONCAT]: expects exactly two arguments", "XX000");
                    if (CORRECTED_CONCAT.replace("[Price]", "[102]").equals(value)) return "DETAIL_PASS";
                    throw new AssertionError("Unexpected price label preview: " + value);
                }
                if ("calc-db-repair".equals(previewMode)) {
                    if (value.equals("ABS([102], 2)")) throw new java.sql.SQLException("Invalid argument count for ABS: 2", "42000", 1582);
                    if (value.equals("1")) return "DETAIL_PASS";
                }
                if (draft.getId() != null || fieldId != 301 || deadline <= System.currentTimeMillis()
                        || draft.getAllFields().size() != 2 || !"[102] * 2".equals(draft.getAllFields().getLast().getOriginName())
                        || draft.getAllFields().getLast().getDeType() != 2)
                    throw new AssertionError("detail preview must use bound field IDs in the unsaved MySQL draft");
                previews.incrementAndGet();
                return "calc-empty".equals(previewMode) ? "NO_PREVIEW_ROWS" : "DETAIL_PASS";
            }
        };
        var registry = new DatasourceSemanticManage(null, null, null, null) {
            @Override public Semantics list(Long source) {
                return new Semantics(source == 11L ? List.of(new TableSemantic(7L, "AI_PROBE", "source table", "one row per payment",
                        true, "", true, false, 1, 0)) : List.of());
            }
            @Override public TableDetails detail(Long source, Long tableId) {
                return new TableDetails(List.of(new FieldSemantic("AI_PROBE", "ID", "warehouse cents", "amount in minor units",
                        "", false, "BIGINT", "", List.of(new ValueReference("P", "source paid")))), 0);
            }
        };
        ordersPlugin.setType("orders-plugin");
        ordersPlugin.setName("Orders");
        ordersPlugin.setAiSqlBaseDialect("calcite");
        var dialectRegistry = new PluginManageApi() {
            @Override public List<XpackPluginsDatasourceVO> queryPluginDs() { return List.of(ordersPlugin); }
            @Override public DatasourceAiDialect queryAiDialect(String type) {
                if ("warehouse".equals(type)) return new DatasourceAiDialect("Warehouse", null, "Use backticks.", pluginDate, true);
                if ("calendar-plugin".equals(type))
                    return new DatasourceAiDialect("Calendar", ordersPlugin.getAiSqlBaseDialect(), null, pluginDate, true);
                return PluginManageApi.super.queryAiDialect(type);
            }
        };
        return new AiCalcFieldScene(metadata, access, preview, new DatasetSqlSemanticTools(metadata, registry),
                registeredDialects == null ? new AiQueryDialect(engine(), dialectRegistry) : registeredDialects, sqlOutputProof);
    }

    // Exercise the actual projection check between the compiled inner query and the provider.
    private String previewProjection(DatasetGroupInfoDTO draft, long fieldId, long deadline, PermissionManage policies) throws Exception {
        var data = new DatasetDataManage();
        ReflectionTestUtils.setField(data, "permissionManage", policies);
        ReflectionTestUtils.setField(data, "datasetTableFieldManage", new DatasetTableFieldManage(null) {
            @Override public DatasetTableFieldDTO selectById(Long id) { return null; }
        });
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForPreview(DatasetGroupInfoDTO dataset) {
                var source = new DatasourceSchemaDTO();
                source.setId(11L);
                source.setType(connector);
                source.setConfiguration("{}");
                if (dataset.getId() != null && (dataset.getAllFields().stream().anyMatch(f -> f.getId() == 102L)
                        || dataset.getUnion().getFirst().getCurrentDsFields().stream().anyMatch(f -> f.getId() == 102L && f.getChecked())))
                    throw new AssertionError("Restricted column reached preview compilation");
                var price = dataset.getAllFields().getFirst();
                String output = dataset.getId() == null ? "hour" : "ID";
                price.setDataeaseName(output);
                return Map.of("sql", "SELECT 23 AS `" + output + "`", "field", List.of(price), "projectedColumns", List.of(output),
                        "dsMap", Map.of(11L, source), "isFullJoin", false);
            }
        });
        var previous = SpringContextUtil.getApplicationContext();
        try (var context = new GenericApplicationContext()) {
            context.getBeanFactory().registerSingleton("es".equals(connector) ? "esProvider" : "calciteProvider", new CalciteProvider() {
                @Override public String transSqlDialect(String sql, Map<Long, DatasourceSchemaDTO> sources, boolean forSqlbot) {
                    return sql;
                }
                @Override public Optional<Boolean> previewSingleRow(DatasourceRequest request) {
                    if (!Objects.equals(request.getExpectedPreviewColumns(), 2))
                        throw new AssertionError("Only the price and candidate should reach the provider");
                    previews.incrementAndGet();
                    return Optional.of(true);
                }
            });
            context.refresh();
            new SpringContextUtil().setApplicationContext(context);
            return data.previewCalcField(draft, fieldId, deadline);
        } finally {
            new SpringContextUtil().setApplicationContext(previous);
        }
    }

    String respond(String mode, int step) throws Exception {
        if ("calc-escaped-key".equals(mode))
            return call("escaped", "propose_calc_field", JSON.writeValueAsString(Map.of("expression", "[Price]",
                    "name", "synthetic-key", "groupType", "q", "deType", "3")).replace("-", "\\u002d"));
        if ("calc-explain".equals(mode))
            return frame(Map.of("content", "The draft converts cents to yuan. An example with rounding is `ROUND([Price] / 100, 2)`."), "stop");
        if ("calc-outage".equals(mode) && step > 1)
            return frame(Map.of("content", "The preview lost its connection. Check the data source and try again."), "stop");
        if ("calc-before-stop".equals(mode) && step == 2) {
            awaitingHistoryStop.countDown();
            if (!releaseHistoryReply.await(10, TimeUnit.SECONDS)) throw new AssertionError("unreleased formula reply");
        }
        if ("calc-refresh-current".equals(mode))
            return step == 1 ? call("recheck", "revalidate_current_formula", "{}") : frame(Map.of("content", "已重新校验"), "stop");
        if (mode.startsWith("calc-concat-")) {
            if (step > 1 && "calc-concat-control".equals(mode)) return frame(Map.of("content", "Check the dataset."), "stop");
            return call("label-" + step, "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", step == 1 ? CONCAT_FORMULA : CORRECTED_CONCAT, "name", "Price label", "groupType", "d", "deType", "0")));
        }
        if (Set.of("calc-mysql", "calc-calcite", "calc-pg", "calc-plugin").contains(mode)) {
            if (step == 1) return call("dates", "read_dialect_guide", "{\"topic\":\"date\"}");
            step--;
        }
        if (mode.startsWith("calc-epoch-")) {
            if (step == 1) return call("dates", "read_dialect_guide", "{\"topic\":\"date\"}");
            if (mode.endsWith("unknown")) return frame(Map.of("content", "请确认时间戳单位是秒还是毫秒。"), "stop");
            String argument = mode.endsWith("seconds") ? "[更新时间]" : "[更新时间] / 1000";
            return step == 2 ? call("datetime", "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", "FROM_UNIXTIME(" + argument + ")", "name", "更新日期", "groupType", "d", "deType", "1")))
                    : frame(Map.of("content", "已转换为日期时间"), "stop");
        }
        var text = textCalculation(mode);
        if (text != null) {
            String candidate = mode.endsWith("reuse") ? text.reference() : text.formula();
            return step == 1 ? call("text-formula", "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", candidate, "name", text.name(), "groupType", "d", "deType", "0")))
                    : frame(Map.of("content", "已校验"), "stop");
        }
        String dateTimeFormat = DATE_TIME_FORMATS.get(mode);
        if (dateTimeFormat != null) {
            return step == 1 ? call("date-time-format", "propose_calc_field", JSON.writeValueAsString(Map.of(
                    "expression", dateTimeFormat, "name", "创建时间_格式化", "groupType", "d", "deType", "0")))
                    : frame(Map.of("content", "已校验"), "stop");
        }
        if (Set.of("calc-history-latest", "calc-history-ambiguous").contains(mode)) {
            if (step == 1) return call("find-validation", "find_historical_step",
                    JSON.writeValueAsString(Map.of("action", "propose_calc_field", "subject", "*", "fields", "*", "selection", mode.endsWith("latest") ? "latest" : "any")));
            return frame(Map.of("content", mode.endsWith("ambiguous") ? "你指的是哪一次校验？" : "Historical validation"), "stop");
        }
        if (Set.of("calc-history-first", "calc-history-second", "calc-history-interrupted").contains(mode)) {
            if (step == 1) return lookupStep(mode.equals("calc-history-second") ? "2.1" : "1.1", "*");
            return mode.equals("calc-history-interrupted") ? frame(Map.of("content", "Partial validation explanation"), "length")
                    : frame(Map.of("content", "Historical validation"), "stop");
        }
        if ("calc-history-choices".equals(mode)) return frame(Map.of("content", "Which revenue convention?\n1. Gross orders\n2. Paid orders only"), "stop");
        if ("calc-history-long-choices".equals(mode)) return frame(Map.of("content",
                "Reporting context. ".repeat(20) + "\n1. Order date\n2. Settlement date\n" + "Example calculation. ".repeat(20)), "stop");
        if ("calc-history".equals(mode)) return frame(Map.of("content", "Historical validation"), "stop");
        String explanation = switch (mode) {
            case "calc-unit-ask" -> "Which Amount do you mean, the source column or the calculated field? What is its unit?";
            case "calc-unit-missing" -> "Which available parameter should I use instead of Scale?";
            case "calc-unit-cents" -> "Divide cents by 100 to return yuan.";
            case "calc-unit-yuan" -> "The input is yuan; keep the same unit.";
            case "calc-unit-literal" -> "The separately named input is in yuan.";
            case "calc-unit-converted" -> "The calculated input is already in yuan; keep the same unit.";
            case "calc-unit-like" -> "Apply the rate only to yuan amounts starting with 1.";
            case "calc-draft-output" -> "Check the dataset preview.";
            default -> "Confirmed detail projection";
        };
        String candidate = switch (mode) {
            case "calc-unit-ask" -> "[Amount] * [Rate]";
            case "calc-unit-missing" -> "[Amount #302] / [Scale]";
            case "calc-unit-cents" -> step == 1 ? "[Amount] / 100 * [Rate]" : "[Amount #102 #102] / 100 * [Rate]";
            case "calc-unit-yuan" -> "[Amount #102 #102] * [Rate]";
            case "calc-unit-converted" -> "[Amount #302] * [Rate]";
            case "calc-unit-literal" -> "[Amount #102 #303] * [Rate]";
            case "calc-unit-like" -> LIKE_FORMULA;

            case "calc-join" -> "[Other] + [Price]";
            case "calc-draft-siblings" -> "[Net price] + [Commission]";
            case "calc-legacy" -> step == 1 ? "ABS([Order date])" : "EXTRACT(MONTH FROM [Order date])";
            case "calc-mysql" -> step == 1 ? "MONTH([Missing date])" : "MONTH([Order date])";
            case "calc-date-override" -> ("pg".equals(ordersPlugin.getAiSqlBaseDialect()) ? "MONTH([Order date])"
                    : "EXTRACT(MONTH FROM [Order date])") + " + [Previous month]";
            case "calc-provider-month" -> "MONTH([Order date]) + [Previous month]";
            case "calc-plugin" -> step == 1 ? "VENDOR_MONTH([Missing date])" : "MONTH([Order date])";
            case "calc-pg" -> step == 1 && "pg".equals(connector) ? "ABS([Order date])"
                    : step == 1 ? "MONTH([Missing date])" : "EXTRACT(MONTH FROM [Order date])";
            case "calc-calcite" -> step == 1 ? "MONTH([Missing date])" : "EXTRACT(MONTH FROM [Order date])";
            case "calc-scalar-function", "calc-unsafe-sibling" -> SCALAR_FORMULA;
            case "calc-scalar-function-missing" -> "DATE_FORMAT([Missing], '%Y')";
            case "calc-scalar-function-incomplete" -> "DATE_FORMAT([Price], )";
            case "calc-scalar-function-dangerous" -> "IFNULL([Price], LoAd_FiLe('sample'))";
            case "calc-scalar-function-session" -> "IFNULL([Price], AbOrT_SeSsIoN(1))";
            case "calc-scalar-function-query" -> "IFNULL([Price], (SELECT(1)))";
            case "calc-scalar-function-zero" -> "IFNULL([Price], RAND())";
            case "calc-draft-output" -> step == 1 ? "COALESCE(raw_price, 0)" : "[单价(元)] * 2";
            case "calc-invalid" -> "[Unknown] * 2";
            case "calc-exhaust" -> "[Missing" + step + "] + 1";
            case "calc-repair" -> step == 1 ? "[Missing] + 1" : formula;
            case "calc-db-repair" -> step == 1 ? "ABS([Price], 2)" : formula;
            case "calc-comment" -> "[Price]-- 2";
            default -> formula;
        };
        return step == 1 || "calc-invalid".equals(mode) || "calc-exhaust".equals(mode)
                || Set.of("calc-unit-cents", "calc-repair", "calc-db-repair", "calc-mysql", "calc-calcite", "calc-pg", "calc-plugin", "calc-legacy", "calc-draft-output").contains(mode) && step == 2
                ? call("formula-" + step, "propose_calc_field", JSON.writeValueAsString(Map.of("expression", candidate,
                        "name", "Double price", "groupType", "q", "deType", "3",
                        "followUp", mode.startsWith("calc-unit-") || Set.of("calc-scalar-function", "calc-before-stop").contains(mode))))
                : frame(Map.of("content", explanation), "stop");
    }

    static String opening() {
        return """
                {"scene":"dataset-calc-field","resourceId":"11","editorId":"calc-301","sql":"","isCross":false,
                 "calcField":{"fieldId":"301","preserveType":true,"dataset":{"pid":"0","isCross":false,
                  "union":[{"currentDs":{"id":"1","datasourceId":"11","type":"db","tableName":"AI_PROBE","info":"{\\"table\\":\\"AI_PROBE\\"}"},
                  "currentDsFields":[{"id":"102","datasetTableId":"1","datasourceId":"11","name":"Price","originName":"ID","checked":true,"deType":2,"extField":0}]}],
                  "allFields":[{"id":"102","datasetTableId":"1","datasourceId":"11","name":"Price","originName":"ID","deType":2,"extField":0,"checked":true,
                  "description":"private-context-value"},{"id":"301","name":"","extField":2,"deType":2,"originName":"","checked":true}]}}}
                """;
    }

    void verifyPermissionCheck(MockMvc mvc) throws Exception {
        var draft = (ObjectNode) JSON.readTree(opening());
        draft.withObject("/calcField/dataset").put("id", "42");
        try {
            for (String check : List.of("tree-unavailable", "columns-unavailable", "denied")) {
                columnPolicy = check;
                writable.set(!"denied".equals(check));
                var response = postCanvas(mvc, draft.put("openKey", "access-" + check));
                var error = JSON.readTree(response.getContentAsByteArray());
                String key = "denied".equals(check) ? "i18n_ai_forbidden" : "i18n_ai_permission_unconfirmed";
                if (response.getStatus() != 403 || !key.equals(error.path("messageKey").asText())
                        || !"REJECTED".equals(error.at("/data/admission").asText()) || error.toString().contains("private-")
                        || error.toString().contains("AI_PROBE"))
                    throw new AssertionError("Expected a safe refusal for " + check + ": " + error);
            }
        } finally {
            columnPolicy = "";
            writable.set(true);
        }
    }

    static void verifyParameterConflict(MockMvc mvc) throws Exception {
        var draft = (ObjectNode) JSON.readTree(opening());
        var fields = draft.withArray("/calcField/dataset/allFields");
        var original = fields.addObject().put("id", "402").put("name", "Commission").put("extField", 2)
                .put("deType", 3).put("checked", true).put("originName", "[102] * [params_901]");
        original.putArray("params").addObject().put("id", "params_901").put("name", "Rate").put("value", "0.05");
        var copy = original.deepCopy().put("id", "403").put("name", "Bonus");
        copy.withObject("/params/0").put("value", "0.06");
        fields.add(copy);
        var response = postCanvas(mvc, draft.put("openKey", "calc-parameter-conflict"));
        var error = JSON.readTree(response.getContentAsByteArray());
        String message = error.path("msg").asText();
        if (response.getStatus() != 400 || !"i18n_ai_calc_parameter_conflict".equals(error.path("messageKey").asText())
                || !"REJECTED".equals(error.at("/data/admission").asText())
                || !message.contains("Commission") || !message.contains("Bonus") || !message.contains("Rate")
                || error.toString().contains("0.06") || error.toString().contains("params_901"))
            throw new AssertionError("A conflicting default should identify both fields and the parameter: " + error);
        var audit = JSON.readTree(mvc.perform(get("/ai/audit/lookup").param("number", error.at("/data/diagnosticId").asText()))
                .andReturn().getResponse().getContentAsByteArray());
        if (audit.size() != 1 || !"calc_parameter_conflict".equals(audit.at("/0/failureCode").asText())
                || audit.toString().contains("Bonus") || audit.toString().contains("Rate") || audit.toString().contains("0.06"))
            throw new AssertionError("Only the safe parameter failure code belongs in the refusal summary");

        copy.withObject("/params/0").put("value", "0.050");
        var session = openCanvas(mvc, draft.put("openKey", "calc-parameter-equal"));
        mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        var params = copy.withArray("/params");
        params.add(params.get(0).deepCopy());
        var duplicate = postCanvas(mvc, draft.put("openKey", "calc-parameter-duplicate"));
        var duplicateError = JSON.readTree(duplicate.getContentAsByteArray());
        if (duplicate.getStatus() != 400 || !"i18n_ai_calc_parameter_duplicate".equals(duplicateError.path("messageKey").asText())
                || !duplicateError.path("msg").asText().contains("Bonus") || !duplicateError.path("msg").asText().contains("Rate"))
            throw new AssertionError("A duplicate within one field is distinct from a copied parameter: " + duplicateError);

        params.remove(1);
        copy.withObject("/params/0").put("value", "private-input");
        var malformed = postCanvas(mvc, draft.put("openKey", "calc-parameter-invalid"));
        var invalidError = JSON.readTree(malformed.getContentAsByteArray());
        if (malformed.getStatus() != 400 || !"i18n_ai_calc_parameter_invalid".equals(invalidError.path("messageKey").asText())
                || !invalidError.path("msg").asText().contains("Bonus") || !invalidError.path("msg").asText().contains("Rate")
                || invalidError.toString().contains("private-input"))
            throw new AssertionError("An invalid parameter should identify its location without exposing its value: " + invalidError);
    }

    void verifyJoinOnlyTable(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests) throws Exception {
        previewMode = "calc-join-only";
        String previous = mode.getAndSet(previewMode);
        requests.clear();
        try {
            var draft = (ObjectNode) JSON.readTree(opening());
            draft.put("isCross", true).withObject("/calcField/dataset").put("isCross", true);
            var root = draft.withObject("/calcField/dataset/union/0");
            var child = root.putArray("childrenDs").addObject();
            child.set("currentDs", root.withObject("/currentDs").deepCopy().put("datasourceId", "12").put("id", "2"));
            child.putArray("currentDsFields");
            var key = child.putObject("unionToParent").put("unionType", "left").putArray("unionFields").addObject();
            key.set("parentField", root.at("/currentDsFields/0"));
            key.putObject("currentField").put("originName", "SECOND_ID").put("extField", 0).put("checked", false);
            var session = openCanvas(mvc, draft);
            var result = terminal(mvc, start(mvc, session, "Double the price"));
            if (!"DETAIL_PASS".equals(result.at("/result/calcField/validation").asText())
                    || requests.isEmpty() || requests.toString().contains("SECOND_ID"))
                throw new AssertionError("Join-only column must stay out of the model request: " + result);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            verifySavedJoinKeys(mvc, draft.deepCopy());
            var column = key.withObject("/currentField");
            var single = draft.deepCopy().put("isCross", false);
            single.withObject("/calcField/dataset").put("isCross", false);
            var joined = single.withObject("/calcField/dataset/union/0/childrenDs/0");
            joined.withObject("/currentDs").put("datasourceId", "11");
            joined.withObject("/unionToParent/unionFields/0/currentField").put("originName", "ID");
            var direct = openCanvas(mvc, single);
            mvc.perform(delete("/ai/conversations/" + direct.path("sessionId").asText()));
            var stale = draft.deepCopy();
            var other = column.deepCopy().put("checked", true).put("name", "Other").put("deType", 2)
                    .put("id", "103").put("datasetTableId", "2").put("datasourceId", "12");
            stale.withArray("/calcField/dataset/allFields").add(other);
            expectCanvasError(mvc, stale, "calc_fields_invalid");
            var nodeField = other.deepCopy().put("checked", false);
            stale.withArray("/calcField/dataset/union/0/childrenDs/0/currentDsFields").add(nodeField);
            expectCanvasError(mvc, stale, "calc_field_selection_mismatch");
            other.remove("checked");
            expectCanvasError(mvc, stale, "calc_field_selection_mismatch");
            other.put("extField", 2).put("originName", "[102] * 2");
            expectCanvasError(mvc, stale, "calc_field_type_mismatch");
            nodeField.put("checked", true);
            other.put("checked", true);
            expectCanvasError(mvc, stale, "calc_field_type_mismatch");
            other.put("extField", 0).put("originName", "SECOND_ID").put("checked", false);
            expectCanvasError(mvc, stale, "calc_field_selection_mismatch");
            stale.withArray("/calcField/dataset/allFields").removeAll();
            expectCanvasError(mvc, stale, "calc_fields_invalid");
            var customDate = draft.deepCopy();
            customDate.withObject("/calcField/dataset/allFields/0").put("deType", 1)
                    .put("dateFormatType", "custom").put("dateFormat", "yyyy年MM月dd日");
            expectCanvasError(mvc, customDate, "calc_date_format_invalid");
            column.put("originName", "UNKNOWN");
            expectCanvasError(mvc, draft, "calc_join_invalid");
            column.put("originName", "SECOND_ID").put("datasourceId", "11");
            expectCanvasError(mvc, draft, "calc_join_invalid");
            column.remove("datasourceId");
            child.remove("currentDsFields");
            expectCanvasError(mvc, draft, "calc_fields_invalid");
            var fields = child.putArray("currentDsFields");
            for (int i = 0; i < 257; i++) fields.add(column.deepCopy().put("id", 1000 + i).put("datasetTableId", "2"));
            expectCanvasError(mvc, draft, "calc_field_limit");
            System.out.println("PASS join-only table, checked formula preview, private join key and definite canvas errors");
        } finally {
            previewMode = "";
            requests.clear();
            mode.set(previous);
        }
    }

    private void verifySavedJoinKeys(MockMvc mvc, ObjectNode draft) throws Exception {
        var dataset = draft.withObject("/calcField/dataset").put("id", "42");
        var root = dataset.withObject("/union/0");
        var child = root.withObject("/childrenDs/0");
        var pair = child.withObject("/unionToParent/unionFields/0");
        var sql = Base64.getEncoder().encodeToString("SELECT SECOND_ID, SECOND_ID AS NEW_KEY FROM AI_PROBE"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        child.withObject("/currentDs").put("type", "sql").put("info", JSON.writeValueAsString(Map.of("sql", sql, "table", "AI_PROBE")));
        savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
        savedDataset.setNodeType("dataset");
        savedDataset.getAllFields().getFirst().setDataeaseName("saved_price");
        try {
            var session = openCanvas(mvc, draft);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            pair.withObject("/currentField").put("originName", "NEW_KEY");
            var changed = openCanvas(mvc, draft);
            mvc.perform(delete("/ai/conversations/" + changed.path("sessionId").asText()));
            pair.withObject("/currentField").put("originName", "NOT_IN_QUERY");
            expectCanvasError(mvc, draft, "calc_join_invalid");
            pair.withObject("/currentField").put("originName", "SECOND_ID");
            pair.set("parentField", root.at("/currentDsFields/0").deepCopy());
            pair.withObject("/parentField").remove("id");
            for (String policy : List.of("hidden", "masked")) {
                columnPolicy = policy;
                var denied = postCanvas(mvc, draft);
                if (denied.getStatus() != 403) throw new AssertionError("Unnumbered " + policy + " join key was permitted");
            }
        } finally {
            columnPolicy = "";
            savedDataset = null;
        }
    }

    private static org.springframework.mock.web.MockHttpServletResponse postCanvas(MockMvc mvc, JsonNode draft) throws Exception {
        return mvc.perform(post("/ai/conversations").header(ErrorResponses.CONTRACT, "2")
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(draft))).andReturn().getResponse();
    }

    private static JsonNode openCanvas(MockMvc mvc, JsonNode draft) throws Exception {
        var response = postCanvas(mvc, draft);
        var session = JSON.readTree(response.getContentAsByteArray());
        if (response.getStatus() != 200 || !session.hasNonNull("sessionId"))
            throw new AssertionError("Join-only table should open: HTTP " + response.getStatus() + " " + session);
        return session;
    }

    private static void expectCanvasError(MockMvc mvc, JsonNode draft, String code) throws Exception {
        var response = postCanvas(mvc, draft);
        var error = JSON.readTree(response.getContentAsByteArray());
        if (response.getStatus() != 400 || !"VALIDATION".equals(error.path("category").asText())
                || !("i18n_ai_" + code).equals(error.path("messageKey").asText()) || error.path("retryable").asBoolean())
            throw new AssertionError("Expected a definite canvas refusal " + code + ", got " + response.getStatus() + " " + error);
    }

    static void verifyOpeningLimit(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests) throws Exception {
        String previous = mode.get();
        int before = requests.size();
        try {
            for (String scenario : List.of("calc-large-expression", "oversized-fields", "invalid-name", "mismatched-info", "missing-info", "invalid-info")) {
                mode.set(scenario);
                var draft = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening());
                var table = draft.withObject("/calcField/dataset/union/0/currentDs");
                switch (scenario) {
                    case "calc-large-expression" -> draft.put("sql", "字".repeat(11000));
                    case "invalid-name" -> table.put("tableName", "private.context").put("info", "{\"table\":\"private.context\"}");
                    case "mismatched-info" -> table.put("info", "{\"table\":\"private-context-value\"}");
                    case "missing-info" -> table.remove("info");
                    case "invalid-info" -> table.put("info", "{");
                }
                boolean limit = scenario.equals("calc-large-expression") || scenario.equals("oversized-fields");
                String reason = limit ? "input_limit" : "calc_table_invalid";
                draft.put("openKey", "limit-" + scenario);
                var open = post("/ai/conversations").header(ErrorResponses.CONTRACT, "2").contentType(MediaType.APPLICATION_JSON);
                var miss = mvc.perform(open.content(JSON.writeValueAsBytes(draft.deepCopy().put("lookupOnly", true)))).andReturn().getResponse();
                if (miss.getStatus() != 409 || JSON.readTree(miss.getContentAsByteArray()).at("/data/admission").isTextual())
                    throw new AssertionError("An early opening lookup cannot refuse or create a session");
                var reply = mvc.perform(open.content(JSON.writeValueAsBytes(draft))).andReturn().getResponse();
                var error = JSON.readTree(reply.getContentAsByteArray());
                String id = error.at("/data/diagnosticId").asText();
                if (!id.equals(error.path("requestId").asText()) || !"REJECTED".equals(error.at("/data/admission").asText()))
                    throw new AssertionError("Expected the retained refusal number for a calculation draft");
                for (boolean lookup : List.of(false, true)) {
                    var replay = mvc.perform(open.content(JSON.writeValueAsBytes(draft.put("lookupOnly", lookup)))).andReturn().getResponse();
                    if (!id.equals(JSON.readTree(replay.getContentAsByteArray()).at("/data/diagnosticId").asText()))
                        throw new AssertionError("The same opening must retain exactly one refusal");
                }
                var result = JSON.readTree(mvc.perform(get("/ai/audit/lookup").param("number", id)).andReturn().getResponse().getContentAsByteArray());
                if (result.size() != 1 || !"REJECTED".equals(result.at("/0/status").asText())
                        || !reason.equals(result.at("/0/failureCode").asText())
                        || !"OPEN".equals(result.at("/0/taskDiagnostics/stage").asText())
                        || !"dataset-calc-field".equals(result.at("/0/feature").asText())
                        || result.toString().contains("private-context-value") || result.toString().contains("private.context") || result.toString().contains("AI_PROBE"))
                    throw new AssertionError("Expected a single safe calculation opening refusal");
                if (reply.getStatus() != (limit ? 500 : 400) || !("i18n_ai_" + reason).equals(error.path("messageKey").asText())
                        || requests.size() != before || reply.getHeader("X-DE-AI-Audit-Request") != null)
                    throw new AssertionError("Opening must explicitly reject invalid input before dispatch: " + scenario
                            + " " + reply.getStatus() + " " + error.path("messageKey"));
            }
        } finally {
            mode.set(previous);
        }
    }

    private void verifySignedJoinKey(MockMvc mvc, ObjectNode editor, List<JsonNode> requests) throws Exception {
        var dataset = editor.withObject("/calcField/dataset").put("id", "42");
        savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
        try {
            savedDataset.setNodeType("dataset");
            savedDataset.getAllFields().removeLast();
            var saved = savedDataset.getUnion().getFirst().getCurrentDs();
            saved.setInfo(" " + saved.getInfo());
            var child = dataset.withObject("/union/0").putArray("childrenDs").addObject();
            child.putObject("currentDs").put("type", "db").put("id", "2").put("datasourceId", "11")
                    .put("tableName", "AI_PROBE").put("info", "{\"table\":\"AI_PROBE\"}");
            child.putArray("currentDsFields");
            var key = child.putObject("unionToParent").put("unionType", "left").putArray("unionFields").addObject();
            key.putObject("parentField").put("originName", "join_code").put("extField", 0);
            key.putObject("currentField").put("originName", "ID").put("extField", 0);
            requests.clear();
            var session = openCanvas(mvc, editor);
            var candidate = terminal(mvc, start(mvc, session, "Double the unit price")).at("/result/calcField");
            if (!"DETAIL_PASS".equals(candidate.path("validation").asText())
                    || !"[102] * 2".equals(candidate.path("boundExpression").asText())
                    || requests.isEmpty() || requests.toString().contains("join_code"))
                throw new AssertionError("Signed ON-only keys must stay private during preview: " + candidate);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            editor.withObject("/calcField/sqlOutputEvidence/1/columns/1").put("type", "VARCHAR");
            expectManualValidation(mvc, editor.toString(), "calc_sql_manual");
            editor.withObject("/calcField").remove("sqlOutputEvidence");
            expectManualValidation(mvc, editor.toString(), "calc_join_invalid");
        } finally {
            savedDataset = null;
        }
    }

    private String draftSql() {
        return "SELECT ROUND(\"单价(元)\", 2) AS \"单价(元)\", join_code FROM orders"
                + ("oracle".equals(connector) ? " WHERE region = '${region}'" : "");
    }

    private String draftVariables() {
        return "oracle".equals(connector) ? "[{\"variableName\":\"region\",\"defaultValue\":\"private-region\",\"defaultValueScope\":\"ALLSCOPE\"}]" : "[]";
    }

    void verifyDraftOutput(MockMvc mvc, MockMvc fieldsMvc, AtomicReference<String> mode, List<JsonNode> requests,
                           AtomicInteger fieldLookups, AtomicLong sourceRevision, AtomicBoolean allowedSource,
                           AtomicReference<Long> workspace) throws Exception {
        mode.set("calc-draft-output");
        previewMode = mode.get();
        String originalDialect = ordersPlugin.getAiSqlBaseDialect();
        ordersPlugin.setAiSqlBaseDialect(null);
        try {
            for (String connection : List.of("orders-plugin", "oracle")) {
                connector = connection;
                var editor = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening());
                var evidence = editor.withObject("/calcField/sqlOutputEvidence");
                var dataset = editor.withObject("/calcField/dataset");
                var node = dataset.withObject("/union/0");
                var table = node.withObject("/currentDs");
                String encoded = Base64.getEncoder().encodeToString(draftSql().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                table.put("type", "sql").put("tableName", "Draft orders").put("sqlVariableDetails", draftVariables())
                        .put("info", JSON.writeValueAsString(Map.of("sql", encoded, "table", "Draft orders")));
                node.withObject("/currentDsFields/0").put("originName", "单价(元)").put("name", "单价(元)");
                dataset.withObject("/allFields/0").put("originName", "单价(元)").put("name", "单价(元)");
                int beforeLookup = fieldLookups.get();
                int beforePreview = previews.get();
                var missingMode = fieldsMvc.perform(post("/datasetData/sqlOutputFields").contentType(MediaType.APPLICATION_JSON)
                        .header("X-DE-Error-Contract", "2").content(table.toString())).andReturn().getResponse();
                var validation = JSON.readTree(missingMode.getContentAsByteArray());
                if (missingMode.getStatus() != 400 || !"VALIDATION".equals(validation.path("category").asText())
                        || !"i18n_error_invalid_parameter".equals(validation.path("messageKey").asText()) || fieldLookups.get() != beforeLookup)
                    throw new AssertionError("Missing SQL execution mode must be rejected before field lookup: " + validation);
                var fields = fieldsMvc.perform(post("/datasetData/sqlOutputFields").contentType(MediaType.APPLICATION_JSON)
                        .content(table.deepCopy().put("isCross", false).toString())).andReturn().getResponse();
                if (fields.getStatus() != 200) throw new AssertionError("Normal SQL-node field lookup must return output evidence: " + fields.getStatus());
                var response = JSON.readTree(fields.getContentAsByteArray());
                if (!"单价(元)".equals(response.at("/fields/0/originName").asText())
                        || !"BIGINT".equals(response.at("/evidence/columns/0/type").asText())
                        || response.at("/evidence/token").asText().isBlank() || fieldLookups.get() != beforeLookup + 1)
                    throw new AssertionError("Field lookup did not produce trusted output: " + response);
                evidence.set("1", response.path("evidence"));
                verifySignedJoinKey(mvc, editor.deepCopy(), requests);
                requests.clear();
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(editor.toString())).andReturn().getResponse().getContentAsByteArray());
                String run = start(mvc, session, "Double the unit price");
                var report = terminal(mvc, run);
                var candidate = report.at("/result/calcField");
                var feedback = JSON.createObjectNode();
                for (var request : requests) for (var message : request.path("messages")) {
                    if (!"tool".equals(message.path("role").asText())) continue;
                    var result = JSON.readTree(message.path("content").asText());
                    feedback.set(result.path("code").asText(), result);
                }
                var argumentHint = io.dataease.ai.support.AiPromptResources.section("tools/editor.md", "calc_argument_invalid");
                if (!"DETAIL_PASS".equals(candidate.path("validation").asText())
                        || !"[单价(元)] * 2".equals(candidate.path("expression").asText())
                        || !"[102] * 2".equals(candidate.path("boundExpression").asText()) || report.path("suggestions").size() != 1
                        || !argumentHint.equals(feedback.at("/invalid_formula/message").asText())
                        || !requests.getFirst().toString().contains("Draft orders")
                        || requests.toString().contains("private-region") || requests.toString().contains("join_code")
                        || requests.toString().contains(response.at("/evidence/token").asText()))
                    throw new AssertionError("Expected a corrected formula validated against the signed SQL draft: " + candidate);
                assertPrivateBindingAbsent(requests);
                var check = JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                        "draftVersion", session.path("draftVersion").asText()));
                var applied = JSON.readTree(mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON)
                        .content(check)).andReturn().getResponse().getContentAsByteArray());
                if (!candidate.equals(applied.path("calcField")) || fieldLookups.get() != beforeLookup + 1 || previews.get() != beforePreview + 2)
                    throw new AssertionError("Each corrected formula must preview once and apply without another query");
                allowedSource.set(false);
                expectDenied(mvc, editor.toString());
                try {
                    mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON).content(check));
                    throw new AssertionError("Revoked data source remained eligible for application");
                } catch (jakarta.servlet.ServletException rejected) {
                    if (!(rejected.getCause() instanceof AiErrors.Failure failure) || !"forbidden".equals(failure.safeCode())) throw rejected;
                } finally {
                    allowedSource.set(true);
                }
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));

                // A signed output cannot make a failed dataset preview applicable.
                var withSibling = editor.deepCopy();
                withSibling.withArray("/calcField/dataset/allFields").addObject()
                        .put("id", "302").put("extField", 2).put("deType", 2).put("checked", true)
                        .put("name", "Other").put("originName", "COALESCE(raw_price, 0)");
                requests.clear();
                var other = openCanvas(mvc, withSibling);
                var failedRun = start(mvc, other, "Double the unit price");
                var blocked = terminal(mvc, failedRun);
                if (!"PREVIEW_FAILED".equals(blocked.at("/result/calcField/validation").asText())
                        || !"dataset_preview_failed".equals(blocked.at("/result/calcField/reason").asText())
                        || blocked.at("/result/calcField").hasNonNull("boundExpression")
                        || !blocked.path("suggestions").isEmpty() || previews.get() != beforePreview + 3
                        || fieldLookups.get() != beforeLookup + 1)
                    throw new AssertionError("A failing sibling must block the suggestion");
                try {
                    mvc.perform(post(failedRun + "/check-application").contentType(MediaType.APPLICATION_JSON).content(
                            JSON.writeValueAsBytes(Map.of("contextVersion", other.path("contextVersion").asText(),
                                    "draftVersion", other.path("draftVersion").asText()))));
                    throw new AssertionError("Unverified formula was applicable");
                } catch (jakarta.servlet.ServletException rejected) {
                    if (!(rejected.getCause() instanceof AiErrors.Failure failure) || !"invalid".equals(failure.safeCode())) throw rejected;
                }
                mvc.perform(delete("/ai/conversations/" + other.path("sessionId").asText()));

                int modelCalls = requests.size();
                evidence.set("99", evidence.remove("1"));
                expectManualValidation(mvc, editor.toString(), "calc_sql_manual");
                evidence.set("1", evidence.remove("99").deepCopy());
                evidence.withObject("/1/columns/0").put("type", "VARCHAR");
                expectManualValidation(mvc, editor.toString(), "calc_sql_manual");
                evidence.set("1", response.path("evidence"));

                node.withObject("/currentDsFields/0").put("originName", "单价（元）");
                dataset.withObject("/allFields/0").put("originName", "单价（元）");
                expectManualValidation(mvc, editor.toString(), "calc_sql_manual");
                node.withObject("/currentDsFields/0").remove("checked");
                expectManualValidation(mvc, editor.toString(), "calc_fields_invalid");
                node.withObject("/currentDsFields/0").put("checked", true);
                node.withObject("/currentDsFields/0").put("originName", "单价(元)");
                dataset.withObject("/allFields/0").put("originName", "单价(元)");

                table.put("sqlVariableDetails", "[{}]");
                expectDenied(mvc, editor.toString());
                table.put("sqlVariableDetails", draftVariables());
                String originalInfo = table.path("info").asText();
                String modifiedSql = Base64.getEncoder().encodeToString("SELECT id FROM orders WHERE id > 0"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                table.put("info", JSON.writeValueAsString(Map.of("sql", modifiedSql, "table", "Draft orders")));
                expectDenied(mvc, editor.toString());
                table.put("info", originalInfo);

                table.put("id", "99");
                expectDenied(mvc, editor.toString());
                table.put("id", "1");
                editor.put("resourceId", "12");
                table.put("datasourceId", "12");
                expectDenied(mvc, editor.toString());
                editor.put("resourceId", "11");
                table.put("datasourceId", "11");
                sourceRevision.incrementAndGet();
                expectDenied(mvc, editor.toString());
                sourceRevision.decrementAndGet();
                workspace.set(42L);
                try {
                    expectDenied(mvc, editor.toString());
                } finally {
                    workspace.set(null);
                }
                if (requests.size() != modelCalls || fieldLookups.get() != beforeLookup + 1 || previews.get() != beforePreview + 3)
                    throw new AssertionError("Stale, tampered and revoked outputs must not enter the model or query the provider");

                // The fixture signs the columns without executing SQL. Even valid evidence must not authorize an unsafe call.
                String unsafe = Base64.getEncoder().encodeToString(draftSql().replace("ROUND", "ABORT_SESSION")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                table.put("info", JSON.writeValueAsString(Map.of("sql", unsafe, "table", "Draft orders")));
                var signed = JSON.readTree(fieldsMvc.perform(post("/datasetData/sqlOutputFields").contentType(MediaType.APPLICATION_JSON)
                        .content(table.deepCopy().put("isCross", false).toString())).andReturn().getResponse().getContentAsByteArray());
                if (signed.at("/evidence/token").asText().isBlank()) throw new AssertionError("Missing signed output for the call check");
                evidence.set("1", signed.path("evidence"));
                expectManualValidation(mvc, editor.toString(), "calc_sql_manual");
            }
            System.out.println("PASS signed SQL drafts and ON-only keys support preview and only validated formulas can be applied");
            System.out.println("PASS unsaved SQL output rejects missing proof, tampering, changes to node, SQL, parameters, source, revision and workspace, and revoked source access");
        } finally {
            previewMode = "";
            connector = "mysql";
            ordersPlugin.setAiSqlBaseDialect(originalDialect);
            mode.set("general");
            requests.clear();
        }
    }

    void verify(AiConversationManage manage, MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests,
                AtomicBoolean secondResourceAllowed, AtomicLong editorMillis) throws Exception {
        String opening = opening();
        // verifyDialects covers direct, plugin and cross-source routing.
        connector = "mysql";
        verifyScalarFunction(mvc, mode, requests, opening);
        verifyDatabaseFeedback(mvc, mode, requests, opening);
        mode.set("calc-escaped-key");
        var credentialSession = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(opening)).andReturn().getResponse().getContentAsString());
        var blocked = terminal(mvc, start(mvc, credentialSession, "Suggest a field"));
        if (!"FAILED".equals(blocked.path("status").asText()) || blocked.toString().contains("synthetic-key")
                || !blocked.path("suggestions").isEmpty() || !blocked.path("events").findParents("callId").isEmpty())
            throw new AssertionError("Reject a decoded credential before publishing tool arguments or executing a proposal");
        mvc.perform(delete("/ai/conversations/" + credentialSession.path("sessionId").asText()));
        verifyDateTimeFormats(mvc, mode, requests, opening);
        ToolConversationRegression.verifyTopicTrace(mvc, mode, requests, opening);
        verifyColumnAccess(mvc, mode, requests, opening);
        verifyIndependentOpen(mvc, mode, opening);
        verifySiblings(mvc, mode, requests, opening);
        requests.clear();
        verifySavedSql(mvc, mode, requests, opening);
        verifyDialects(mvc, mode, requests, opening);
        verifyEpochTimestamps(mvc, mode, requests, opening);
        for (var example : TEXT_CALCULATIONS) verifyTextCalculation(mvc, mode, requests, opening, example);
        requests.clear();
        verifyJoin(mvc, mode, opening, secondResourceAllowed);
        requests.clear();
        mode.set("calc-explain");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(opening.replace("\"sql\":\"\"", "\"sql\":\"[Price] / 100\"")))
                .andReturn().getResponse().getContentAsString());
        var example = terminal(mvc, start(mvc, session, "What does my formula do? Show me how rounding would work."));
        if (!requests.getFirst().at("/messages/0/content").asText().contains("[Price] / 100")
                || !example.at("/result/text").asText().contains("ROUND([Price] / 100, 2)")
                || !"EXPLANATION".equals(example.at("/result/type").asText()) || example.path("result").hasNonNull("calcField")
                || example.path("result").hasNonNull("candidateId") || !example.path("suggestions").isEmpty())
            throw new AssertionError("A complete example in the answer must remain ordinary text: " + example);
        requests.clear();
        mode.set("calc-detail");
        int detailPreviews = previews.get();
        var run = start(mvc, session, "Double the price");
        var result = terminal(mvc, run);
        var candidate = result.path("result").path("calcField");
        if (requests.size() != 1 || result.path("suggestions").size() != 1 || !result.at("/result/text").asText().isBlank())
            throw new AssertionError("A simple formula should be delivered without requesting a closing sentence: " + result);
        if (!"DETAIL_PASS".equals(candidate.path("validation").asText()) || !formula.equals(candidate.path("expression").asText())
                || !"Double price".equals(candidate.path("name").asText()) || candidate.path("deType").asInt() != 3
                || !result.path("result").path("sql").isNull() || previews.get() != detailPreviews + 1
                || !requests.getFirst().toString().contains("Price") || requests.toString().contains("private-context-value")
                || requests.toString().contains("sample-secret")) throw new AssertionError("bounded detail projection: " + result);
        String inherited = requests.getFirst().at("/messages/0/content").asText();
        if (!inherited.contains("warehouse cents") || !inherited.contains("source paid") || !inherited.contains("one row per payment"))
            throw new AssertionError("Missing AI-generated datasource meanings for a physical field without dataset semantics");
        assertPrivateBindingAbsent(requests);
        var application = JSON.writeValueAsBytes(Map.of("contextVersion",session.path("contextVersion").asText(),
                "draftVersion",session.path("draftVersion").asText()));
        var applied = mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON).content(application))
                .andReturn().getResponse();
        if (!JSON.readTree(applied.getContentAsString()).path("calcField").equals(candidate)) throw new AssertionError("application projection");
        requests.clear(); mode.set("calc-invalid");
        var bad = terminal(mvc, start(mvc, session, "Double the wholesale price"));
        assertPrivateBindingAbsent(requests);
        if (!"COMPLETED".equals(bad.path("status").asText()) || previews.get() != detailPreviews + 1
                || !"INVALID".equals(bad.at("/result/calcField/validation").asText())
                || !"[Unknown] * 2".equals(bad.at("/result/calcField/expression").asText()))
            throw new AssertionError("unknown field must stop before the datasource preview");
        for (String scenario : List.of("calc-repair", "calc-exhaust", "calc-comment", "calc-outage", "calc-db-repair", "calc-sibling", "calc-unsafe-sibling")) {
            requests.clear();
            mode.set(scenario);
            previewMode = scenario;
            String data = opening;
            if ("calc-exhaust".equals(scenario)) data = data.replace("\"sql\":\"\"", "\"sql\":\"[Price] + 123\"");
            if (scenario.endsWith("sibling")) data = opening.replace("{\"id\":\"301\",\"name\":\"\"", """
                    {"id":"302","name":"Other","extField":2,"deType":2,"checked":true,"originName":"%s"},{"id":"301","name":""
                    """.strip().formatted(scenario.equals("calc-sibling") ? "1 / 0" : "CaNcEl_SeSsIoN(1)"));
            var isolated = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(data))
                    .andReturn().getResponse().getContentAsString());
            var path = start(mvc, isolated, "Calculate the field");
            var report = terminal(mvc, path);
            var field = report.at("/result/calcField");
            String expected = switch (scenario) {
                case "calc-exhaust", "calc-comment" -> "INVALID";
                case "calc-outage", "calc-sibling", "calc-unsafe-sibling" -> "PREVIEW_FAILED";
                default -> "DETAIL_PASS";
            };
            if (!expected.equals(field.path("validation").asText())
                    || report.toString().contains("private-driver-value") || requests.toString().contains("private-driver-value"))
                throw new AssertionError(scenario + " " + field + " sends=" + requests.size());
            if ("calc-outage".equals(scenario) && (!requests.toString().contains("preview_connection_failed")
                    || !report.at("/result/text").asText().contains("lost its connection")
                    || report.path("suggestions").size() != 0 || field.hasNonNull("boundExpression")))
                throw new AssertionError("A failed preview must allow an explanation without an applicable candidate: " + report);
            if ("calc-repair".equals(scenario)) {
                if (!requests.get(1).toString().contains("invalid_formula") || !requests.get(1).toString().contains("[Missing] + 1")
                        || report.path("attemptNumber").asInt() != 1)
                    throw new AssertionError("automatic correction must use the rejected formula in this answer");
                var validations = report.path("events").findParents("callId").stream()
                        .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText())).toList();
                if (validations.size() != 2 || validations.get(0).path("callId").equals(validations.get(1).path("callId"))
                        || !"INVALID".equals(JSON.readTree(validations.getFirst().path("result").asText()).path("status").asText())
                        || !"DETAIL_PASS".equals(JSON.readTree(validations.getLast().path("result").asText()).path("status").asText())
                        || validations.toString().contains("boundExpression"))
                    throw new AssertionError("Both actual formula validations must be visible without private bindings");
            }
            if ("calc-exhaust".equals(scenario)) {
                if (!report.path("retryEligible").asBoolean()) throw new AssertionError("exhausted validation should allow manual retry");
                requests.clear(); mode.set("calc-detail");
                var retried = JSON.readTree(mvc.perform(post(path + "/retry").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(Map.of("expectedAttemptId", report.path("attemptId").asText(),
                                "retryKey", "retry-exhausted-formula")))).andReturn().getResponse().getContentAsByteArray());
                var next = terminal(mvc, "/ai/conversations/" + isolated.path("sessionId").asText() + "/executions/" + retried.path("executionId").asText());
                var messages = requests.getFirst().path("messages");
                String userInput = messages.get(messages.size() - 1).path("content").asText();
                if (!report.path("taskId").equals(next.path("taskId")) || !report.path("attemptId").equals(next.path("sourceAttemptId"))
                        || !messages.get(0).path("content").asText().contains("[Price] + 123")
                        || !userInput.contains("Calculate the field") || !userInput.contains("[Missing3] + 1")
                        || !userInput.contains("invalid_formula") || !userInput.contains("propose_calc_field")
                        || !"DETAIL_PASS".equals(next.at("/result/calcField/validation").asText()))
                    throw new AssertionError("manual retry must retain question, rejected candidate, validation reason and attempt lineage");
                assertPrivateBindingAbsent(requests);
            }
            if ("calc-comment".equals(scenario) && (!"invalid_formula".equals(field.path("reason").asText())
                    || field.hasNonNull("boundExpression")))
                throw new AssertionError("A comment must not be rewritten as arithmetic: " + field);
            if ("calc-db-repair".equals(scenario)) {
                var messages = requests.get(1).path("messages");
                var reply = messages.path(messages.size() - 1);
                if (!"tool".equals(reply.path("role").asText()) || !"formula-1".equals(reply.path("tool_call_id").asText()))
                    throw new AssertionError("Expected the first formula validation before correction");
                var feedback = JSON.readTree(reply.path("content").asText());
                if (!"INVALID".equals(feedback.path("status").asText())
                        || !"formula_execution_failed".equals(feedback.path("code").asText())
                        || !"Invalid argument count for ABS: 2".equals(feedback.path("databaseError").asText()))
                    throw new AssertionError("The Provider must diagnose the incorrect argument count: " + feedback);
            }
            if (!"DETAIL_PASS".equals(expected)) {
                if (field.path("reason").asText().isBlank()) throw new AssertionError("missing finite failure reason");
                if ("calc-exhaust".equals(scenario) && !field.path("expression").asText().equals("[Missing3] + 1"))
                    throw new AssertionError("must retain final failed candidate");
                try {
                    if (mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON)
                            .content(JSON.writeValueAsBytes(Map.of("contextVersion", isolated.path("contextVersion").asText(),
                                    "draftVersion", isolated.path("draftVersion").asText()))))
                            .andReturn().getResponse().getStatus() < 400) throw new AssertionError("failed formula was applicable");
                } catch (jakarta.servlet.ServletException rejected) {
                    if (!(rejected.getCause() instanceof AiErrors.Failure)) throw rejected;
                }
            }
            mvc.perform(delete("/ai/conversations/" + isolated.path("sessionId").asText()));
        }
        for (String boundary : List.of("calc-stop", "calc-revoke")) {
            mode.set(boundary); requests.clear();
            previewStarted = new CountDownLatch(1); previewRelease = new CountDownLatch(1);
            previewMode = boundary;
            var isolated = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening))
                    .andReturn().getResponse().getContentAsString());
            String path = start(mvc, isolated, "Calculate the field");
            if (!previewStarted.await(5, TimeUnit.SECONDS)) throw new AssertionError("preview never started");
            try {
                if (boundary.equals("calc-stop")) {
                    var stopped = JSON.readTree(mvc.perform(post(path + "/stop")).andReturn().getResponse().getContentAsString());
                    if (!stopped.path("status").asText().equals("CANCELLED")) throw new AssertionError("preview still running");
                    previewRelease.countDown();
                    var cancelled = terminal(mvc, path);
                    if (!cancelled.path("result").isNull() || cancelled.toString().contains("SUCCEEDED"))
                        throw new AssertionError("cancelled validation returned a candidate");
                } else {
                    writable.set(false);
                    denied(mvc, path);
                }
            } finally {
                previewRelease.countDown(); writable.set(true);
                mvc.perform(delete("/ai/conversations/" + isolated.path("sessionId").asText()));
            }
            if (requests.size() != 1) throw new AssertionError("cancelled/revoked preview requested model correction");
        }
        previewMode = "";
        writable.set(false);
        try {
            if (mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON).content(application))
                    .andReturn().getResponse().getStatus() < 400) throw new AssertionError("stale grant enabled application");
        } catch (jakarta.servlet.ServletException rejected) {
            if (!(rejected.getCause() instanceof AiErrors.Failure)) throw rejected;
        } finally {
            writable.set(true);
            requests.clear();
        }
        var saved = opening.replace("\"pid\":\"0\"", "\"id\":\"42\",\"pid\":\"0\"");
        var reopened = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(saved))
                .andReturn().getResponse().getContentAsByteArray());
        if (reopened.path("sessionId").asText().isBlank()) throw new AssertionError("authorized saved dataset must open");
        writable.set(false);
        try {
            expectDenied(mvc, saved);
        } finally { writable.set(true); }
        expectDenied(mvc, saved.replace("\"id\":\"42\"", "\"id\":\"43\""));
        expectDenied(mvc, opening.replace("\"pid\":\"0\"", "\"pid\":\"43\""));
        mvc.perform(delete("/ai/conversations/" + reopened.path("sessionId").asText()));
        // An unfinished author input is useful to the model even though it cannot run as a candidate.
        requests.clear();
        mode.set("calc-detail");
        String manual = "[Price] * (";
        var manualOpening = JSON.readValue(opening, com.fasterxml.jackson.databind.node.ObjectNode.class);
        manualOpening.put("sql", manual);
        var manualSession = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(manualOpening))).andReturn().getResponse().getContentAsByteArray());
        terminal(mvc, start(mvc, manualSession, "Finish my formula"));
        if (!requests.getFirst().path("messages").get(0).path("content").asText().contains(manual))
            throw new AssertionError("manual formula basis missing in model request");
        mvc.perform(delete("/ai/conversations/" + manualSession.path("sessionId").asText()));
        verifyUnits(mvc, mode, requests, opening);
        var service = ConversationSocketRegression.editorServer(manage);
        try (var http = new ConversationSocketRegression.ConnectedEditorHttp()) {
            service.start();
            verifyHistoricalValidation(http, mode, requests, opening, "http://127.0.0.1:" + service.getPort() + "/de2api/ai/conversations", editorMillis);
        } finally {
            service.stop();
            service.destroy();
        }
        System.out.println("PASS calculated-field HTTP conversation, bounded private preview, correction/exhaustion/duplicate, safe failure classification, canonical application, cancellation and revocation");
    }
    private void verifyHistoricalValidation(ConversationSocketRegression.ConnectedEditorHttp http, AtomicReference<String> mode,
                                            List<JsonNode> requests, String opening, String base, AtomicLong editorMillis) throws Exception {
        var editor = JSON.readValue(opening, com.fasterxml.jackson.databind.node.ObjectNode.class);
        editor.put("editorId", "history-calc");
        var original = http.ok("POST", base, editor);
        requests.clear();
        mode.set("calc-detail");
        previewMode = "calc-empty";
        var first = http.ask(base, original, "Double the price");
        previewMode = "";
        var field = first.at("/result/calcField");
        if (!"COMPLETED".equals(first.path("status").asText()) || !"NO_PREVIEW_ROWS".equals(field.path("validation").asText())
                || !"[102] * 2".equals(field.path("boundExpression").asText()) || first.path("retryEligible").asBoolean())
            throw new AssertionError("An empty preview must return the validated field binding: " + first);
        editorMillis.addAndGet(TimeUnit.MINUTES.toMillis(31));
        var applied = http.ok("POST", base + "/" + original.get("sessionId").asText() + "/executions/"
                + first.get("executionId").asText() + "/check-application", Map.of(
                "contextVersion", original.get("contextVersion").asText(), "draftVersion", original.get("draftVersion").asText()));
        if (!field.equals(applied.path("calcField"))) throw new AssertionError("Empty preview application lost its validated formula");
        assertPrivateBindingAbsent(requests);
        int originalPreviews = previews.get();
        mode.set("calc-history-choices");
        http.ask(base, original, "Which revenue convention?");
        mode.set("calc-history");
        http.ask(base, original, "两个都看看");
        http.ask(base, original, "確認：排除退款；接下來都用英文。");
        editor.put("sql", "[Price] + 77");
        editor.put("previousSessionId", original.path("sessionId").asText());
        var edited = http.ok("POST", base, editor);
        requests.clear();
        mode.set("calc-history-first");
        var explained = http.ask(base, edited, "第一次回答的第 1 步校验的是哪个公式？");
        if (previews.get() != originalPreviews || !"EXPLANATION".equals(explained.at("/result/type").asText()))
            throw new AssertionError("Historical explanation must not validate or recommend the edited formula");
        var messages = requests.getFirst().path("messages");
        String outbound = messages.toString();
        if (outbound.indexOf("两个都看看") > outbound.indexOf("接下來都用英文")
                || !outbound.contains("Gross orders") || !outbound.contains("Paid orders only")
                || !outbound.contains("两个都看看") || !outbound.contains("排除退款") || !outbound.contains("接下來都用英文"))
            throw new AssertionError("Keep language requests and both alternatives in the order the author saw them");
        for (var previous : earlierDialogue(messages)) {
            if (!original.path("resourceId").equals(previous.at("/target/resourceId")))
                throw new AssertionError("Each retained answer must identify its original resource");
        }
        var evidence = historicalResult(requests).path("evidence");
        if (!formula.equals(evidence.path("expression").asText()) || !"NO_PREVIEW_ROWS".equals(evidence.path("status").asText())
                || !messages.get(0).path("content").asText().contains("[Price] + 77"))
            throw new AssertionError("The prior validation must identify its submitted expression, separately from the edited basis: " + evidence);
        for (var message : messages) {
            if (message.has("tool_calls") || "tool".equals(message.path("role").asText())
                    || message.path("content").asText().contains("private-context-value")
                    || message.path("content").asText().contains("boundExpression") || message.path("content").asText().contains("[102] * 2"))
                throw new AssertionError("A historical explanation replayed tool data or private formula bindings");
        }
        mode.set("calc-history-latest");
        requests.clear();
        var lastValidation = http.ask(base, edited, "上一次校验的公式是什么？");
        if (!"COMPLETED".equals(lastValidation.path("status").asText()) || requests.size() != 2 || previews.get() != originalPreviews)
            throw new AssertionError("Looking up the last validation must return its evidence without another preview: " + lastValidation);
        var lookupMessage = requests.getLast().path("messages").get(requests.getLast().path("messages").size() - 1);
        var found = JSON.readTree(lookupMessage.path("content").asText());
        if (!"tool".equals(lookupMessage.path("role").asText()) || !formula.equals(found.at("/evidence/expression").asText())
                || !"NO_PREVIEW_ROWS".equals(found.at("/evidence/status").asText()) || found.path("answerNumber").asInt() != 1)
            throw new AssertionError("Last validation must skip intervening explanations and identify the exact proposal: " + found);
        mode.set("calc-history-interrupted");
        requests.clear();
        String interrupted = http.startTurn(base + "/" + edited.get("sessionId").asText(), edited.get("contextVersion").asText(), "第一次回答的第 1 步校验结果");
        var failure = http.finish(interrupted);
        var frozenStep = historicalResult(requests);
        requests.clear();
        mode.set("calc-history-first");
        var retry = http.ok("POST", interrupted + "/retry",
                Map.of("retryKey", "retry-history-question", "expectedAttemptId", failure.get("attemptId").asText()));
        http.finish(base + "/" + edited.get("sessionId").asText() + "/executions/" + retry.get("executionId").asText());
        var retryMessages = requests.getFirst().path("messages");
        var retryInput = JSON.readTree(retryMessages.get(retryMessages.size() - 1).path("content").asText());
        if (!frozenStep.path("evidence").has("expression") || !frozenStep.equals(historicalResult(requests))
                || !retryInput.path("previousAttemptDiagnostics").hasNonNull("reason") || previews.get() != originalPreviews)
            throw new AssertionError("Retrying a historical question must preserve its original evidence alongside the failure diagnostic");
        mode.set("calc-refresh-current");
        requests.clear();
        previewMode = "current-formula";
        var refreshed = http.ask(base, edited, "重新校验当前公式");
        if (requests.size() != 2 || previews.get() != originalPreviews + 1 || !"COMPLETED".equals(refreshed.path("status").asText())
                || !"EXPLANATION".equals(refreshed.at("/result/type").asText()) || refreshed.at("/result/calcField").isObject()
                || !refreshed.toString().contains("NO_PREVIEW_ROWS") || !refreshed.toString().contains("[Price] + 77"))
            throw new AssertionError("Fresh validation must preview the current frozen formula once: " + refreshed);
        String attempts = requests.getFirst().path("messages").toString();
        if (!attempts.contains("FAILED") || !attempts.contains("Partial validation explanation") || !attempts.contains("Historical validation")
                || !attempts.contains("第一次回答的第 1 步校验结果") || attempts.contains("previousAttemptDiagnostics"))
            throw new AssertionError("A follow-up must keep the interrupted answer distinct from its retry");
        var revalidation = requests.getLast().path("messages");
        if (!"NO_PREVIEW_ROWS".equals(JSON.readTree(revalidation.get(revalidation.size() - 1).path("content").asText()).path("status").asText()))
            throw new AssertionError("Model must receive the empty-preview verdict when revalidating the current formula");
        assertPrivateBindingAbsent(requests);
        previewMode = "";
        originalPreviews = previews.get();
        mode.set("calc-history-ambiguous");
        requests.clear();
        var clarified = http.ask(base, edited, "之前校验的那个公式是哪一版？");
        var matches = requests.getLast().path("messages");
        var versions = JSON.readTree(matches.get(matches.size()-1).path("content").asText());
        if (!"COMPLETED".equals(clarified.path("status").asText()) || !"AMBIGUOUS".equals(versions.path("lookup").asText())
                || versions.path("candidates").size() != 2 || !versions.toString().contains("[Price] + 77")
                || !versions.toString().contains(formula) || versions.toString().contains("[102]") || previews.get() != originalPreviews)
            throw new AssertionError("Several prior validations require one question identifying the two visible versions: " + versions);
        mode.set("calc-history");
        String id = edited.path("sessionId").asText();
        requests.clear();
        writable.set(false);
        try {
            var denied = http.request("POST", base + "/" + id + "/executions", Map.of("contextVersion",
                    edited.path("contextVersion").asText(), "text", "上一次校验的公式"), "writer", null);
            if (denied.statusCode() != 403) throw new AssertionError("Revoked historical formula: " + denied);
            if (!requests.isEmpty() || previews.get() != originalPreviews)
                throw new AssertionError("Revoked history reached the model or preview");
        } finally { writable.set(true); }
        http.ok("DELETE", base + "/" + id, null);

        editor.remove("previousSessionId");
        var fresh = http.ok("POST", base, editor);
        requests.clear();
        mode.set("calc-history-first");
        http.ask(base, fresh, "第一次回答的第 1 步");
        var lookup = historicalResult(requests);
        if (!"MISSING".equals(lookup.path("lookup").asText()) || lookup.has("evidence"))
            throw new AssertionError("New conversation exposed an earlier formula validation");
        // An older oversized paste can be abbreviated without losing the middle of a recent clarification.
        mode.set("calc-history");
        http.ask(base, fresh, "Earlier paste: " + "x".repeat(3200) + "omitted middle" + "y".repeat(3200)
                + "\nConfirmed: exclude service_fee.");
        mode.set("calc-history-choices");
        http.ask(base, fresh, "Context ".repeat(230) + "This topic in English. Exclude refunds. "
                + "Details ".repeat(230) + "Which convention?");
        mode.set("calc-history");
        http.ask(base, fresh, "2");
        requests.clear();
        http.ask(base, fresh, "What did I choose?");
        var history = earlierDialogue(requests.getFirst().path("messages"));
        String older = history.get(1).path("author").asText();
        String choices = history.get(2).path("text").asText();
        if (!older.startsWith("Earlier paste:") || !older.endsWith("exclude service_fee.") || older.contains("omitted middle")
                || !history.get(2).path("author").asText().contains("This topic in English. Exclude refunds.")
                || !choices.contains("Gross orders") || !choices.contains("Paid orders only")
                || !"2".equals(history.get(3).path("author").asText()))
            throw new AssertionError("Shorten the oversized paste but keep the recent clarification, choices and numeric reply");

        mode.set("calc-history-long-choices");
        http.ask(base, fresh, "Keep answering in English. " + "Order details ".repeat(460) + "Which date should we use?");
        mode.set("calc-history");
        requests.clear();
        http.ask(base, fresh, "第二个");
        var followUp = requests.getFirst().path("messages");
        var question = JSON.readTree(followUp.get(followUp.size() - 1).path("content").asText());
        var prior = question.path("earlierDialogue");
        var latest = prior.get(prior.size() - 1);
        String author = latest.path("author").asText();
        String options = latest.path("text").asText();
        if (!"第二个".equals(question.path("userMessage").asText()) || question.has("choice")
                || !author.startsWith("Keep answering in English.") || !author.endsWith("Which date should we use?")
                || !options.contains("1. Order date") || !options.contains("2. Settlement date"))
            throw new AssertionError("A long question must leave room for the options a typed follow-up refers to");
        http.ok("DELETE", base + "/" + fresh.path("sessionId").asText(), null);
        verifyStoppedFormula(http, mode, requests, opening, base);
    }

    private void verifyStoppedFormula(ConversationSocketRegression.ConnectedEditorHttp http, AtomicReference<String> mode, List<JsonNode> requests, String opening, String base) throws Exception {
        var session = http.ok("POST", base, JSON.readTree(opening));
        requests.clear();
        mode.set("calc-before-stop");
        var path = http.startTurn(base + "/" + session.get("sessionId").asText(), session.get("contextVersion").asText(), "Validate the price");
        JsonNode stopped;
        try {
            if (!awaitingHistoryStop.await(5, TimeUnit.SECONDS)) throw new AssertionError("No continuation after validation");
            stopped = http.ok("POST", path + "/stop", null);
            if (!"CANCELLED".equals(stopped.path("status").asText())) throw new AssertionError(stopped);
        } finally { releaseHistoryReply.countDown(); }

        mode.set("calc-invalid");
        requests.clear();
        var retry = http.ok("POST", path + "/retry",
                Map.of("retryKey", "history-retry", "expectedAttemptId", stopped.get("attemptId").asText()));
        var rerun = http.finish(base + "/" + session.get("sessionId").asText() + "/executions/" + retry.get("executionId").asText());
        if (!"invalid_formula".equals(rerun.at("/result/calcField/reason").asText()))
            throw new AssertionError("The editor should receive the validation reason");
        var count = previews.get();
        for (var entry : List.of(Map.entry(1, "DETAIL_PASS"), Map.entry(2, "INVALID"))) {
            requests.clear();
            mode.set(entry.getKey() == 1 ? "calc-history-first" : "calc-history-second");
            http.ask(base, session, entry.getKey() == 1 ? "第1轮回答的第 1 步原公式结果" : "第二輪回答的第 1 步原公式结果");
            if (entry.getKey() == 1) {
                var messages = requests.getFirst().path("messages");
                var history = earlierDialogue(messages);
                var interrupted = history.get(0);
                var retried = history.get(1);
                if (!"CANCELLED".equals(interrupted.path("status").asText())
                        || !formula.equals(interrupted.at("/suggestions/0/text").asText())
                        || !"DETAIL_PASS".equals(interrupted.at("/suggestions/0/validation").asText())
                        || retried.path("retryOf").asInt() != interrupted.path("answerNumber").asInt()
                        || !"INVALID".equals(retried.at("/suggestions/0/validation").asText()))
                    throw new AssertionError("The stopped card and the rejected retry must stay on their own answers");
            }
            var step = historicalResult(requests);
            if (step.path("answerNumber").asInt() != entry.getKey() || !entry.getValue().equals(step.at("/evidence/status").asText()) || previews.get() != count
                    || entry.getKey() == 2 && !"invalid_formula".equals(step.at("/evidence/code").asText()))
                throw new AssertionError("Stopped and retried answers must retain separate model-visible validation facts: " + step);
        }
        http.ok("DELETE", base + "/" + session.get("sessionId").asText(), null);
        System.out.println("PASS historical formula A/B, stopped answer and retry, no new preview, editor-only detail, revoked access and new conversation");
    }

    private static JsonNode historicalResult(List<JsonNode> requests) throws Exception {
        if (requests.size() != 2) throw new AssertionError("Expected a history lookup then one continuation: " + requests.size());
        var initial = requests.getFirst().path("messages");
        var first = initial.get(initial.size() - 1);
        String firstText = first.path("content").asText();
        if (!"user".equals(first.path("role").asText()) || firstText.startsWith("{") && JSON.readTree(firstText).has("historicalStep")
                || initial.toString().contains("tool_call_id"))
            throw new AssertionError("The initial request may not replay a historical step");
        var continued = requests.getLast().path("messages");
        var result = continued.get(continued.size() - 1);
        if (!"tool".equals(result.path("role").asText()) || !"history-step".equals(result.path("tool_call_id").asText())
                || result.toString().contains("boundExpression") || result.toString().contains("[102] * 2"))
            throw new AssertionError("Expected only public historical formula evidence in the lookup reply");
        return JSON.readTree(result.path("content").asText());
    }

    private void assertPrivateBindingAbsent(List<JsonNode> requests) {
        for (var request : requests) for (var message : request.path("messages")) {
            if (!"tool".equals(message.path("role").asText())) continue;
            String content = message.path("content").asText();
            if (content.contains("expression") || content.contains("boundExpression") || content.contains("[102]"))
                throw new AssertionError("Model received private formula result");
        }
    }

    private void verifyUnits(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        var editor = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
        var fields = (com.fasterxml.jackson.databind.node.ArrayNode) editor.at("/calcField/dataset/allFields");
        var raw = (com.fasterxml.jackson.databind.node.ObjectNode) fields.get(0);
        raw.put("name", "Amount").put("semanticConfirmed", true).put("semanticBusinessName", "Invoiced total")
                .put("semanticDescription", "Minor currency units before rounding");
        ((com.fasterxml.jackson.databind.node.ObjectNode) fields.get(1)).putArray("params").addObject()
                .put("id", "params_9210000000000000003").put("name", "Rate").put("value", "0.8");
        var converted = fields.addObject().put("id", "302").put("name", "Amount").put("extField", 2)
                .put("deType", 3).put("checked", true).put("originName", "[102] / [params_88]")
                .put("semanticConfirmed", false).put("semanticDescription", "Amount converted to yuan");
        fields.addObject().put("id", "303").put("name", "Amount #102").put("extField", 2)
                .put("deType", 3).put("checked", true).put("originName", "[102] + 1");
        converted.putArray("params").addObject().put("id", "params_88").put("name", "Scale").put("value", "100");
        var table = (com.fasterxml.jackson.databind.node.ObjectNode) editor.at("/calcField/dataset/union/0/currentDs");
        table.put("semanticConfirmed", true).put("semanticGrain", "one row per invoice");
        raw.put("semanticAliases", "posted amount")
                .put("semanticValueReferences", "[{\"value\":\"A\",\"meaning\":\"settled locally\"}]");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(editor))).andReturn().getResponse().getContentAsByteArray());
        for (String unit : List.of("ask", "missing", "cents", "yuan", "converted", "literal", "like")) {
            String scenario = "calc-unit-" + unit;
            requests.clear(); mode.set(scenario); previewMode = scenario;
            var question = switch (unit) {
                case "ask" -> "Calculate the amount";
                case "missing" -> "Divide the converted amount by the Scale parameter";
                case "cents" -> "用发票原始金额乘 Rate，结果用元，解释一下单位换算。";
                case "literal" -> "Use the field literally named Amount #102";
                case "like" -> "Apply Rate to the calculated amount in yuan if it starts with 1, otherwise return 0";
                case "yuan" -> "For this turn use the physical amount which is already yuan times Rate";
                default -> "Use the calculated amount already converted to yuan times Rate";
            };
            var result = terminal(mvc, start(mvc, session, question)).path("result");
            String context = requests.getFirst().path("messages").get(0).path("content").asText();
            if (!context.contains("one row per invoice") || !context.contains("posted amount") || !context.contains("settled locally")
                    || context.contains("warehouse cents") || context.contains("one row per payment"))
                throw new AssertionError("Dataset field and table semantics take precedence");
            if (!context.contains("Invoiced total") || !context.contains("Minor currency units")
                    || !context.contains("Amount #102 #102") || !context.contains("Amount #302")
                    || !context.contains("Rate") || !context.contains("Amount converted to yuan") || context.contains("private-context-value"))
                throw new AssertionError("Missing visible draft references or meanings, or exposed private context");
            if (unit.equals("cents") && (!requests.toString().contains("CLARIFY_FIELD")
                    || !"[102] / 100 * [params_9210000000000000003]".equals(result.at("/calcField/boundExpression").asText())))
                throw new AssertionError("The author already identified the source field. A qualified correction should bind it and Rate: " + result);
            if (unit.equals("like") && (!LIKE_FORMULA.equals(result.at("/calcField/expression").asText())
                    || !BOUND_LIKE_FORMULA.equals(result.at("/calcField/boundExpression").asText())
                    || requests.toString().contains("params_9210000000000000003")))
                throw new AssertionError("LIKE must preserve the expression and bind only the field and its parameter: " + result);
            if (unit.equals("ask")) {
                if (!"EXPLANATION".equals(result.path("type").asText()) || !requests.toString().contains("CLARIFY_FIELD"))
                    throw new AssertionError("Expected clarification for the bare duplicate name: " + result);
            } else if (unit.equals("missing")) {
                if (!"INVALID".equals(result.at("/calcField/validation").asText()) || result.path("calcField").hasNonNull("boundExpression")
                        || result.hasNonNull("candidateId") || context.contains("params_88") || !result.path("text").asText().contains("Scale"))
                    throw new AssertionError("A sibling's parameter is unavailable to this formula: " + result);
            } else if (!result.path("text").asText().contains("yuan")
                    || result.path("calcField").path("boundExpression").asText().isBlank()
                    || !"DETAIL_PASS".equals(result.path("calcField").path("validation").asText()))
                throw new AssertionError("Unit-specific formula must pass: " + result);
        }
        previewMode = "";
        mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        mode.set("calc-unit-ask");
        for (boolean localTable : List.of(true, false)) {
            for (boolean localField : List.of(true, false)) {
                var draft = editor.deepCopy();
                var draftTable = (com.fasterxml.jackson.databind.node.ObjectNode) draft.at("/calcField/dataset/union/0/currentDs");
                var draftField = (com.fasterxml.jackson.databind.node.ObjectNode) draft.at("/calcField/dataset/allFields/0");
                draftTable.put("semanticConfirmed", false);
                draftField.put("semanticConfirmed", false);
                if (!localTable) draftTable.remove("semanticGrain");
                if (!localField) draftField.remove(List.of("semanticBusinessName", "semanticDescription",
                        "semanticAliases", "semanticValueReferences"));
                requests.clear();
                var mixed = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(draft))).andReturn().getResponse().getContentAsByteArray());
                terminal(mvc, start(mvc, mixed, "Calculate the amount"));
                var prompt = requests.getFirst().at("/messages/0/content").asText();
                if (prompt.contains("Invoiced total") != localField || prompt.contains("warehouse cents") == localField
                        || prompt.contains("settled locally") != localField || prompt.contains("source paid") == localField)
                    throw new AssertionError("Incorrect field meaning for localTable=" + localTable + ", localField=" + localField);
                if (prompt.contains("one row per invoice") != localTable || prompt.contains("one row per payment") == localTable
                        || prompt.contains("source table") == localTable)
                    throw new AssertionError("Incorrect table meaning for localTable=" + localTable + ", localField=" + localField);
                mvc.perform(delete("/ai/conversations/" + mixed.path("sessionId").asText()));
            }
        }
        System.out.println("PASS calculated-field clarification, dataset semantic priority, independent source fallback, parameters and units");
    }

    private void verifyColumnAccess(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
        var dataset = (com.fasterxml.jackson.databind.node.ObjectNode) tree.at("/calcField/dataset");
        dataset.put("id", "42");
        savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
        savedDataset.setNodeType("dataset"); savedDataset.setLastUpdateTime(99L);
        savedDataset.getAllFields().getFirst().setDataeaseName("saved_price");
        licensed = true;
        for (var api : List.of(InteractiveAuthApi.class, ColumnPermissionsApi.class, RowPermissionsApi.class))
            licensedBeans.put(api.getName(), java.lang.reflect.Proxy.newProxyInstance(api.getClassLoader(), new Class[]{api},
                    (proxy, method, args) -> null));
        previewMode = "calc-column-policy";
        mode.set(previewMode);
        try {
            for (var api : List.of(ColumnPermissionsApi.class, RowPermissionsApi.class)) {
                var removed = licensedBeans.remove(api.getName());
                expectDenied(mvc, tree.toString());
                licensedBeans.put(api.getName(), removed);
            }
            for (String restriction : List.of("hidden", "masked")) {
                requests.clear();
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
                String path = start(mvc, session, "Double the price");
                if (!"DETAIL_PASS".equals(terminal(mvc, path).at("/result/calcField/validation").asText())) throw new AssertionError("Authorized price");
                columnPolicy = restriction;
                try {
                    var response = mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON).content(
                            JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                                    "draftVersion", session.path("draftVersion").asText())))).andReturn().getResponse();
                    if (response.getStatus() < 400) throw new AssertionError("Column revocation allowed application");
                } catch (jakarta.servlet.ServletException revoked) {
                    if (!(revoked.getCause() instanceof AiErrors.Failure failure) || !"scope_changed".equals(failure.safeCode())) throw revoked;
                }
                requests.clear();
                session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
                terminal(mvc, start(mvc, session, "Calculate a value"));
                String prompt = requests.getFirst().at("/messages/0/content").asText();
                if (prompt.contains("Price") || prompt.contains("warehouse cents") || prompt.contains("source paid"))
                    throw new AssertionError("Restricted column appeared in the model field list");
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                columnPolicy = "";
            }
            verifyRestrictedProjection(mvc, mode, requests, tree);
        } finally {
            licensed = false; licensedBeans.clear(); savedDataset = null; columnPolicy = ""; previewMode = ""; connector = "mysql";
        }
    }

    private void verifyRestrictedProjection(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, ObjectNode opening) throws Exception {
        record Projection(String source, String policy, String column, String alias, boolean selected, ProjectionResult result) {}
        previewMode = "calc-projection";
        for (var test : List.of(
                new Projection("es", "masked", "HOUR", "saved_price", true, ProjectionResult.CORRECTED),
                new Projection("mysql", "hidden", "PRIVATE_CODE", "hour", true, ProjectionResult.CORRECTED),
                new Projection("es", "masked", "HOUR", "saved_price", false, ProjectionResult.ORIGINAL),
                new Projection("mysql", "masked", "HOUR", "saved_price", true, ProjectionResult.ORIGINAL),
                new Projection("mysql", "hidden-both", "PRIVATE_CODE", "hour", true, ProjectionResult.DATASET_FAILED),
                new Projection("mysql", "hidden", "PRIVATE_CODE", "hour", true, ProjectionResult.DATASET_FAILED))) {
            boolean dependency = test.result() == ProjectionResult.DATASET_FAILED;
            boolean hiddenSibling = "hidden-both".equals(test.policy());
            mode.set(hiddenSibling ? "formula-batch-projection-acl-sibling"
                    : dependency ? "formula-batch-projection-acl-dependency" : "formula-batch-projection-acl");
            connector = test.source();
            columnPolicy = test.policy();
            var editor = opening.deepCopy();
            var dataset = editor.withObject("/calcField/dataset");
            var root = dataset.withObject("/union/0");
            root.withObject("/currentDs").put("type", "es".equals(connector) ? "es" : "db");
            var price = dataset.withObject("/allFields/0").put("id", "103");
            var restricted = root.withObject("/currentDsFields/0").put("name", "Private amount")
                    .put("originName", test.column()).put("dataeaseName", test.alias()).put("checked", test.selected());
            root.withArray("currentDsFields").add(price);
            if (test.selected()) dataset.withArray("allFields").add(restricted);
            if (dependency) dataset.withArray("allFields").addObject().put("id", "302").put("name", hiddenSibling ? "Private calculation" : "Hours")
                    .put("extField", 2).put("deType", 2).put("checked", true).put("originName", CalcFieldCorrectionBatchRegression.HOURS);
            savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
            savedDataset.setNodeType("dataset");
            restricted.remove("dataeaseName"); // Only the saved dataset supplies the trusted output alias.
            requests.clear();
            int before = previews.get();
            var session = openCanvas(mvc, editor);
            try {
                var page = terminal(mvc, start(mvc, session, "Double the price"));
                CalcFieldCorrectionBatchRegression.verifyProjection(page, requests, test.result());
                String transcript = requests.toString();
                if (transcript.contains("Private amount") || transcript.contains("saved_price") || transcript.contains("PRIVATE_CODE")
                        || hiddenSibling && (transcript.contains("Private calculation") || transcript.contains(CalcFieldCorrectionBatchRegression.HOURS))
                        || requests.getFirst().at("/messages/0/content").asText().contains("\"column\":\"HOUR\"")
                        || previews.get() != before + (dependency ? 0 : 1))
                    throw new AssertionError("Unexpected preview count or disclosure of a restricted column: " + test);
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        System.out.println("PASS restricted ES columns and saved aliases protect native arguments without exposing hidden or masked fields");
    }

    private void verifyIndependentOpen(MockMvc mvc, AtomicReference<String> mode, String opening) throws Exception {
        mode.set("calc-open-concurrency");
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        datasetRead = new CountDownLatch(1);
        releaseRead = new CountDownLatch(1);
        try {
            var blocked = executor.submit(() -> openAs(mvc, 1L, opening.replace("\"pid\":\"0\"", "\"id\":\"42\",\"pid\":\"0\"")));
            if (!datasetRead.await(5, TimeUnit.SECONDS)) throw new AssertionError("saved dataset resolution did not enter");
            var unrelated = executor.submit(() -> openAs(mvc, 2L, "{\"scene\":\"dataset-sql\",\"editorId\":\"another-editor\",\"sql\":\"\"}"));
            if (unrelated.get(2, TimeUnit.SECONDS).path("sessionId").asText().isBlank())
                throw new AssertionError("Unrelated editor did not open");
            releaseRead.countDown();
            if (blocked.get(5, TimeUnit.SECONDS).path("sessionId").asText().isBlank()) throw new AssertionError("Saved editor failed");
        } finally {
            releaseRead.countDown();
            executor.shutdown();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            datasetRead = null;
        }
    }

    private JsonNode openAs(MockMvc mvc, long actor, String opening) throws Exception {
        io.dataease.permission.util.V3UserUtil.setUid(actor);
        try {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(opening)).andReturn().getResponse().getContentAsByteArray());
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            return session;
        } finally { io.dataease.permission.util.V3UserUtil.clear(); }
    }

    private void verifySiblings(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
        var fields = (com.fasterxml.jackson.databind.node.ArrayNode) tree.at("/calcField/dataset/allFields");
        var group = fields.addObject().put("id", "401").put("name", "Price band").put("extField", 3)
                .put("originName", "102").put("deType", 0).put("otherGroup", "Other");
        group.putArray("groupList").addObject().put("name", "Small").put("min", "0").put("max", "100")
                .put("minTerm", "le").put("maxTerm", "lt");
        var rate = fields.addObject().put("id", "402").put("name", "Commission").put("extField", 2).put("deType", 3)
                .put("checked", true).put("originName", "[102] * [params_901]");
        rate.putArray("params").addObject().put("id", "params_901").put("name", "Rate").put("value", "0.05");
        fields.add(rate.deepCopy().put("id", "403").put("name", "Commission copy"));
        var digit = fields.addObject().put("id", "404").put("name", "First digit").put("extField", 2).put("deType", 0)
                .put("originName", "SUBSTRING([102], 1, 1)");
        fields.addObject().put("id", "405").put("name", "Net price").put("extField", 2).put("deType", 3)
                .put("checked", true).put("originName", "[102] - [402]");
        requests.clear(); mode.set("calc-draft-siblings"); previewMode = mode.get();
        try {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
            if (!"DETAIL_PASS".equals(terminal(mvc, start(mvc, session, "Add net price and commission")).at("/result/calcField/validation").asText())
                    || !requests.getFirst().toString().contains("Net price") || !requests.getFirst().toString().contains("Commission")
                    || requests.getFirst().toString().contains("Price band") || requests.getFirst().toString().contains("params_901"))
                throw new AssertionError("An ordinary group, copied parameter and text calculation must coexist in preview");
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));

            // All projected formulas run together. A scalar function in a sibling or a dependency can use the same preview.
            for (var sibling : List.of(digit, rate)) {
                requests.clear();
                String original = sibling.path("originName").asText();
                sibling.put("originName", "IFNULL(" + original + ", 0)");
                session = openCanvas(mvc, tree);
                var field = terminal(mvc, start(mvc, session, "Add net price and commission")).at("/result/calcField");
                String context = requests.getFirst().at("/messages/0/content").asText();
                if (!"DETAIL_PASS".equals(field.path("validation").asText())
                        || !"[405] + [402]".equals(field.path("boundExpression").asText())
                        || !context.contains("Net price") || !context.contains("First digit") || context.contains("params_901"))
                    throw new AssertionError("Bound siblings must remain available to the preview: " + field);
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                sibling.put("originName", original);
            }
            requests.clear();
            digit.put("originName", "RAND()");
            session = openCanvas(mvc, tree);
            var previewed = terminal(mvc, start(mvc, session, "Add net price and commission")).at("/result/calcField");
            if (!"DETAIL_PASS".equals(previewed.path("validation").asText())
                    || !"[405] + [402]".equals(previewed.path("boundExpression").asText()))
                throw new AssertionError("A safe zero-argument sibling must allow preview: " + previewed);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));

            requests.clear();
            rate.put("originName", "IFNULL([102], pG_SleEP(1))");
            session = openCanvas(mvc, tree);
            var field = terminal(mvc, start(mvc, session, "Add net price and commission")).at("/result/calcField");
            if (!"INVALID".equals(field.path("validation").asText()) || field.hasNonNull("boundExpression")
                    || requests.getFirst().at("/messages/0/content").asText().contains("Net price"))
                throw new AssertionError("A dangerous dependency cannot be exposed or applied: " + field);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        } finally { previewMode = ""; }
    }

    private void verifySavedSql(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
        var dataset = (com.fasterxml.jackson.databind.node.ObjectNode) tree.at("/calcField/dataset");
        dataset.put("id", "42");
        var table = (com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/union/0/currentDs");
        String query = Base64.getEncoder().encodeToString(("SELECT ID FROM AI_PROBE /* ABORT_SESSION(1) */ "
                + "WHERE 'CANCEL_SESSION(1)' <> ''").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        table.put("type", "sql").put("tableName", "AI_PROBE").put("info", JSON.writeValueAsString(Map.of("sql", query, "table", "AI_PROBE")));
        var outputColumn = (com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/union/0/currentDsFields/0");
        outputColumn.putNull("datasourceId");
        savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
        savedDataset.setNodeType("dataset"); savedDataset.setLastUpdateTime(99L);
        requests.clear();
        mode.set("calc-saved-sql"); previewMode = mode.get();
        try {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
            if (!"DETAIL_PASS".equals(terminal(mvc, start(mvc, session, "Double the saved query's price")).at("/result/calcField/validation").asText()))
                throw new AssertionError("Saved read-only SQL columns must preview");
            var prompt = requests.getFirst().toString();
            if (prompt.contains("warehouse cents") || prompt.contains("one row per payment"))
                throw new AssertionError("A SQL node named after a physical table must not inherit its datasource semantics");
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            outputColumn.put("datasourceId", "12");
            expectDenied(mvc, tree.toString());
            outputColumn.put("datasourceId", "11");
            for (String sql : List.of("SELECT \"ABORT_SESSION\" /* comment */ (1) AS ID", "SELECT NEXT VALUE FOR test_sequence AS ID")) {
                String blocked = Base64.getEncoder().encodeToString(sql.getBytes());
                table.put("info", JSON.writeValueAsString(Map.of("sql", blocked, "table", "AI_PROBE")));
                savedDataset.getUnion().getFirst().getCurrentDs().setInfo(table.path("info").asText());
                expectManualValidation(mvc, tree.toString(), "calc_sql_manual");
            }
            table.put("info", JSON.writeValueAsString(Map.of("sql", Base64.getEncoder().encodeToString(
                    "SELECT AI_PROBE.ID AS ID FROM AI_PROBE".getBytes()), "table", "AI_PROBE")));
            for (String policy : List.of("hidden", "row")) {
                columnPolicy = policy;
                try {
                    mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(tree.toString()));
                    throw new AssertionError("Changed SQL and retained field IDs need manual validation under " + policy);
                } catch (jakarta.servlet.ServletException expected) {
                    if (!(expected.getCause() instanceof AiErrors.Failure failure) || !"calc_sql_manual".equals(failure.safeCode())) throw expected;
                } finally { columnPolicy = ""; }
            }
            String projected = Base64.getEncoder().encodeToString("SELECT ID AS AMOUNT FROM AI_PROBE".getBytes());
            table.put("info", JSON.writeValueAsString(Map.of("sql", projected, "table", "AI_PROBE")));
            ((com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/union/0/currentDsFields/0")).put("originName", "AMOUNT").put("id", "103");
            ((com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/allFields/0")).put("originName", "AMOUNT").put("id", "103");
            for (boolean saved : List.of(true, false)) {
                if (!saved) dataset.remove("id");
                requests.clear();
                var changed = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
                var field = terminal(mvc, start(mvc, changed, "Double the projected amount")).at("/result/calcField");
                if (!"DETAIL_PASS".equals(field.path("validation").asText()) || !"[103] * 2".equals(field.path("boundExpression").asText()))
                    throw new AssertionError("Current simple SELECT projection did not bind");
                mvc.perform(delete("/ai/conversations/" + changed.path("sessionId").asText()));
            }
            connector = "pg";
            String pgQuery = "SELECT \"ID\" AS Amount FROM \"AI_PROBE\"";
            table.put("info", JSON.writeValueAsString(Map.of("sql", Base64.getEncoder().encodeToString(pgQuery.getBytes()), "table", "AI_PROBE")));
            ((com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/union/0/currentDsFields/0")).put("originName", "amount");
            ((com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/allFields/0")).put("originName", "amount");
            requests.clear();
            var pg = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
            if (!"DETAIL_PASS".equals(terminal(mvc, start(mvc, pg, "Double the projected amount")).at("/result/calcField/validation").asText()))
                throw new AssertionError("PostgreSQL draft projection must retain its physical identifiers and folded alias");
            mvc.perform(delete("/ai/conversations/" + pg.path("sessionId").asText()));
            connector = "mysql";
            table.put("info", JSON.writeValueAsString(Map.of("sql", Base64.getEncoder().encodeToString("SELECT 2 AS ID".getBytes()), "table", "AI_PROBE")));
            expectDenied(mvc, tree.toString());

            dataset.put("id", "42");
            String labeled = Base64.getEncoder().encodeToString("SELECT ID AS `交付周期（天）` FROM AI_PROBE"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            table.put("info", JSON.writeValueAsString(Map.of("sql", labeled, "table", "AI_PROBE")));
            outputColumn.put("originName", "交付周期（天）");
            dataset.withObject("/allFields/0").put("originName", "交付周期（天）");
            savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
            savedDataset.setNodeType("dataset");
            requests.clear();
            var savedSession = openCanvas(mvc, tree);
            var savedField = terminal(mvc, start(mvc, savedSession, "Double the saved value")).at("/result/calcField");
            if (!"DETAIL_PASS".equals(savedField.path("validation").asText()) || !"[103] * 2".equals(savedField.path("boundExpression").asText()))
                throw new AssertionError("Saved SQL output with a unit must still bind and preview: " + savedField);
            mvc.perform(delete("/ai/conversations/" + savedSession.path("sessionId").asText()));
            outputColumn.put("originName", "交付周期(天)");
            dataset.withObject("/allFields/0").put("originName", "交付周期(天)");
            expectManualValidation(mvc, tree.toString(), "calc_fields_invalid");
        } finally { savedDataset = null; previewMode = ""; }
    }

    private void verifyJoin(MockMvc mvc, AtomicReference<String> mode, String opening, AtomicBoolean secondAllowed) throws Exception {
        previewMode = "calc-join";
        mode.set(previewMode);
        var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
        var dataset = (com.fasterxml.jackson.databind.node.ObjectNode) tree.at("/calcField/dataset");
        tree.put("isCross", true); dataset.put("isCross", true);
        var root = (com.fasterxml.jackson.databind.node.ObjectNode) dataset.at("/union/0");
        var child = root.deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode) child.get("currentDs")).put("datasourceId", "12").put("id", "2");
        var right = (com.fasterxml.jackson.databind.node.ObjectNode) child.at("/currentDsFields/0");
        right.put("datasourceId", "12").put("datasetTableId", "2").put("id", "103").put("originName", "SECOND_ID").put("name", "Other");
        var join = child.putObject("unionToParent");
        var key = join.put("unionType", "full").putArray("unionFields").addObject();
        key.set("parentField", root.at("/currentDsFields/0")); key.set("currentField", right);
        root.putArray("childrenDs").add(child);
        ((com.fasterxml.jackson.databind.node.ArrayNode) dataset.get("allFields")).add(right);
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(tree.toString())).andReturn().getResponse().getContentAsByteArray());
        var path = start(mvc, session, "Add the two joined values");
        if (!"DETAIL_PASS".equals(terminal(mvc, path).at("/result/calcField/validation").asText()))
            throw new AssertionError("authorized joined physical fields must preview");
        secondAllowed.set(false);
        try {
            expectDenied(mvc, tree.toString());
            try {
                var response = mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(Map.of("contextVersion",session.path("contextVersion").asText(),
                                "draftVersion",session.path("draftVersion").asText())))).andReturn().getResponse();
                if (response.getStatus() < 400) throw new AssertionError("revoked secondary source allowed application");
            } catch (jakarta.servlet.ServletException denied) {
                if (!(denied.getCause() instanceof AiErrors.Failure failure) || !"forbidden".equals(failure.safeCode())) throw denied;
            }
        } finally { secondAllowed.set(true); }
        expectDenied(mvc, tree.toString().replace("\"isCross\":true", "\"isCross\":false"));
        expectDenied(mvc, tree.toString().replace("\"resourceId\":\"11\"", "\"resourceId\":\"12\""));
        mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        previewMode = "";
    }

    private void verifyTextCalculation(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening,
                                       TextCalculation example) throws Exception {
        for (boolean cross : List.of(false, true)) {
            var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening);
            tree.put("isCross", cross);
            var calc = tree.withObject("/calcField");
            calc.put("preserveType", false);
            var dataset = calc.withObject("/dataset");
            dataset.put("isCross", cross);
            var fields = (com.fasterxml.jackson.databind.node.ArrayNode) dataset.get("allFields");
            for (var raw : List.of(fields.get(0), dataset.at("/union/0/currentDsFields/0"))) {
                ((com.fasterxml.jackson.databind.node.ObjectNode) raw).put("name", example.field()).put("originName", example.column()).put("deType", 0);
            }
            try {
                for (boolean reuse : List.of(false, true)) {
                    requests.clear();
                    previewMode = example.mode() + (reuse ? "reuse" : "create");
                    mode.set(previewMode);
                    var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                            .content(JSON.writeValueAsBytes(tree))).andReturn().getResponse().getContentAsByteArray());
                    String run = start(mvc, session, reuse ? "引用已保存的" + example.name() : example.question());
                    var answer = terminal(mvc, run);
                    var candidate = answer.at("/result/calcField");
                    if (!"DETAIL_PASS".equals(candidate.path("validation").asText())
                            || !(reuse ? example.reference() : example.formula()).equals(candidate.path("expression").asText())
                            || !(reuse ? "[301]" : example.bound()).equals(candidate.path("boundExpression").asText())
                            || !candidate.path("deType").isIntegralNumber() || candidate.path("deType").asInt() != 0
                            || !"d".equals(candidate.path("groupType").asText()))
                        throw new AssertionError(example.name() + " suggestion, cross=" + cross + ", reuse=" + reuse + ": " + answer);
                    var applied = JSON.readTree(mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON)
                            .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                                    "draftVersion", session.path("draftVersion").asText())))).andReturn().getResponse().getContentAsByteArray());
                    if (!applied.path("calcField").equals(candidate)) throw new AssertionError("Application lost the checked text formula");
                    mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                    if (!reuse) {
                        var saved = (com.fasterxml.jackson.databind.node.ObjectNode) fields.get(1);
                        saved.put("name", candidate.path("name").asText()).put("groupType", "d").put("deType", 0)
                                .put("originName", candidate.path("boundExpression").asText());
                        dataset.put("id", "42");
                        savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
                        savedDataset.setNodeType("dataset"); savedDataset.setLastUpdateTime(99L);
                        calc.put("fieldId", "302");
                        fields.addObject().put("id", "302").put("name", "").put("extField", 2).put("deType", 0)
                                .put("originName", "").put("checked", true);
                    }
                }
            } finally { savedDataset = null; previewMode = ""; }
        }
    }

    private void verifyDatabaseFeedback(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        for (String scenario : List.of("calc-concat-new", "calc-concat-edit", "calc-refresh-current", "calc-concat-control")) {
            boolean recheck = "calc-refresh-current".equals(scenario);
            boolean controlFailed = "calc-concat-control".equals(scenario);
            mode.set(scenario);
            previewMode = recheck ? "calc-concat-new" : scenario;
            requests.clear();
            var draft = (ObjectNode) JSON.readTree(opening);
            draft.withObject("/calcField/dataset/allFields/1").put("deType", 0);
            if ("calc-concat-edit".equals(scenario)) draft.put("sql", "CONCAT([Price], ' EUR')");
            if (recheck) draft.withObject("/calcField").put("currentExpression", CONCAT_FORMULA);
            var session = openCanvas(mvc, draft);
            try {
                var report = terminal(mvc, start(mvc, session, recheck ? "Check the current formula" : "Label the price in USD"));
                if (requests.size() != 2 || !"COMPLETED".equals(report.path("status").asText())
                        || report.toString().contains("databaseError") || report.toString().contains("expects exactly two arguments")
                        || report.toString().contains("private-driver-value") || requests.toString().contains("private-driver-value"))
                    throw new AssertionError("Expected two model requests and only public validation details for " + scenario);
                assertPrivateBindingAbsent(requests);
                var messages = requests.getLast().path("messages");
                var reply = messages.get(messages.size() - 1);
                String callId = recheck ? "recheck" : "label-1";
                if (!"tool".equals(reply.path("role").asText()) || !callId.equals(reply.path("tool_call_id").asText()))
                    throw new AssertionError("Missing formula validation result for " + scenario);
                var feedback = JSON.readTree(reply.path("content").asText());
                if (controlFailed) {
                    if (!"PREVIEW_FAILED".equals(feedback.path("status").asText())
                            || !"Division by zero".equals(feedback.path("databaseError").asText())
                            || !"dataset_preview_failed".equals(feedback.path("code").asText()) || !report.path("suggestions").isEmpty())
                        throw new AssertionError("A failed control cannot implicate the formula: " + feedback);
                    continue;
                }
                String detail = feedback.path("databaseError").asText();
                if (!"INVALID".equals(feedback.path("status").asText()) || !"formula_execution_failed".equals(feedback.path("code").asText())
                        || !detail.contains("CONCAT") || !detail.contains("expects exactly two arguments"))
                    throw new AssertionError("Incorrect database feedback for " + scenario + ": " + feedback);
                if (recheck) {
                    if (!report.path("suggestions").isEmpty()) throw new AssertionError("Unexpected applicable suggestion for " + scenario);
                } else if (!"DETAIL_PASS".equals(report.at("/result/calcField/validation").asText())
                        || !CORRECTED_CONCAT.equals(report.at("/result/calcField/expression").asText()))
                    throw new AssertionError("Expected the corrected formula for " + scenario);

                if ("calc-concat-new".equals(scenario)) {
                    requests.clear();
                    mode.set("calc-history-first");
                    terminal(mvc, start(mvc, session, "What happened in the first validation?"));
                    var evidence = historicalResult(requests).path("evidence");
                    if (!"formula_execution_failed".equals(evidence.path("code").asText()) || evidence.has("databaseError")
                            || requests.toString().contains("expects exactly two arguments"))
                        throw new AssertionError("The database explanation must stay in the correction turn");
                }
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                previewMode = "";
                requests.clear();
            }
        }
    }

    private void verifyScalarFunction(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        requests.clear();
        mode.set("calc-scalar-function");
        previewMode = mode.get();
        int previousPreviews = previews.get();
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            String run = start(mvc, session, "Format the price as a year");
            var page = terminal(mvc, run);
            var candidate = page.at("/result/calcField");
            var messages = requests.get(1).path("messages");
            var feedback = JSON.readTree(messages.get(messages.size() - 1).path("content").asText());
            var events = page.path("events").findValuesAsText("result");
            if (!"DETAIL_PASS".equals(feedback.path("status").asText())
                    || !"DETAIL_PASS".equals(candidate.path("validation").asText())
                    || !SCALAR_FORMULA.equals(candidate.path("expression").asText())
                    || !SCALAR_FORMULA.replace("[Price]", "[102]").equals(candidate.path("boundExpression").asText())
                    || events.stream().noneMatch(value -> value.contains("DETAIL_PASS") && value.contains("DATE_FORMAT"))
                    || previews.get() != previousPreviews + 1)
                throw new AssertionError("DATE_FORMAT must reach the preview once: " + page);
            assertPrivateBindingAbsent(requests);
            byte[] apply = JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                    "draftVersion", session.path("draftVersion").asText()));
            var checked = JSON.readTree(mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON)
                    .content(apply)).andReturn().getResponse().getContentAsByteArray());
            if (!candidate.equals(checked.path("calcField")) || previews.get() != previousPreviews + 1)
                throw new AssertionError("Checking application must not rerun the preview");
            for (String invalid : List.of("missing", "incomplete", "dangerous", "session", "query")) {
                requests.clear();
                mode.set("calc-scalar-function-" + invalid);
                var unusable = terminal(mvc, start(mvc, session, "Correct the formula")).at("/result/calcField");
                if (!"INVALID".equals(unusable.path("validation").asText())
                        || !"invalid_formula".equals(unusable.path("reason").asText())
                        || unusable.hasNonNull("boundExpression") || previews.get() != previousPreviews + 1)
                    throw new AssertionError("Invalid references and malformed calls cannot be applied: " + unusable);
            }
            requests.clear();
            mode.set("calc-scalar-function-zero");
            previewMode = mode.get();
            var previewed = terminal(mvc, start(mvc, session, "Use a random fallback")).at("/result/calcField");
            if (!"DETAIL_PASS".equals(previewed.path("validation").asText())
                    || !"IFNULL([102], RAND())".equals(previewed.path("boundExpression").asText())
                    || previews.get() != previousPreviews + 2)
                throw new AssertionError("A safe zero-argument call must reach the preview once: " + previewed);
        } finally {
            previewMode = "";
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            requests.clear();
        }
    }

    private void verifyDateTimeFormats(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        String input = opening.replace("\"Price\"", "\"created_at\"").replace("\"preserveType\":true", "\"preserveType\":false")
                .replace("\"deType\":2,\"extField\":0", "\"deType\":1,\"extField\":0");
        connector = "pg";
        try {
            for (var example : DATE_TIME_FORMATS.entrySet()) {
                requests.clear();
                previewMode = example.getKey();
                mode.set(previewMode);
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(input))
                        .andReturn().getResponse().getContentAsByteArray());
                try {
                    var page = terminal(mvc, start(mvc, session, "Format created_at as text"));
                    var candidate = page.at("/result/calcField");
                    if (!"DETAIL_PASS".equals(candidate.path("validation").asText())
                            || !example.getValue().equals(candidate.path("expression").asText())
                            || !example.getValue().replace("[created_at]", "[102]").equals(candidate.path("boundExpression").asText()))
                        throw new AssertionError("The date and time formula must pass shared preview: " + page);
                    assertPrivateBindingAbsent(requests);
                } finally {
                    mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                    requests.clear();
                }
            }
        } finally {
            connector = "mysql";
            previewMode = "";
        }
    }

    private void verifyEpochTimestamps(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        String input = opening.replace("\"Price\"", "\"更新时间\"").replace("\"preserveType\":true", "\"preserveType\":false");
        for (var unit : List.of("seconds", "millis", "unknown")) {
            requests.clear();
            previewMode = "calc-epoch-" + unit;
            mode.set(previewMode);
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(input))
                    .andReturn().getResponse().getContentAsByteArray());
            String run = start(mvc, session, unit.equals("unknown") ? "Convert the timestamp to a datetime" : "Convert the " + unit + " timestamp to a datetime");
            var result = terminal(mvc, run).path("result");
            var messages = requests.get(1).path("messages");
            String date = JSON.readTree(messages.get(messages.size() - 1).path("content").asText()).path("date").asText();
            if (!date.contains("FROM_UNIXTIME(timestamp_column)") || !date.contains("FROM_UNIXTIME(timestamp_column / 1000)")
                    || !date.contains("单位未知时先确认单位")) throw new AssertionError("Missing Unix timestamp units in MySQL date guide");
            if (unit.equals("unknown")) {
                if (!"EXPLANATION".equals(result.path("type").asText()) || result.hasNonNull("calcField"))
                    throw new AssertionError("An unspecified timestamp unit requires clarification before a suggestion");
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                continue;
            }
            var candidate = result.path("calcField");
            String expected = unit.equals("seconds") ? "FROM_UNIXTIME([更新时间])" : "FROM_UNIXTIME([更新时间] / 1000)";
            if (!"CALC_FIELD_SUGGESTION".equals(result.path("type").asText()) || !"DETAIL_PASS".equals(candidate.path("validation").asText())
                    || candidate.path("deType").asInt(-1) != 1 || !"d".equals(candidate.path("groupType").asText())
                    || !expected.equals(candidate.path("expression").asText()))
                throw new AssertionError("Missing datetime suggestion for " + unit + ": " + result);
            var applied = JSON.readTree(mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                            "draftVersion", session.path("draftVersion").asText())))).andReturn().getResponse().getContentAsByteArray());
            if (!applied.path("calcField").equals(candidate)) throw new AssertionError("Cannot apply checked datetime suggestion for " + unit);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
        previewMode = "";
    }

    void verifyElasticsearchIndex(MockMvc mvc, String opening) throws Exception {
        String index = opening.replace("\"type\":\"db\"", "\"type\":\"es\"");
        expectManualValidation(mvc, index, "calc_canvas_manual");
        String logs = index.replace("AI_PROBE", "logs-2025.01").replace("\"Price\"", "\"Event time\"")
                .replace("\"originName\":\"ID\"", "\"originName\":\"@timestamp\"")
                .replace("\"deType\":2,\"extField\":0", "\"deType\":1,\"extField\":0");
        String legacy = logs.replace("\"type\":\"es\"", "\"type\":\"db\"");
        expectDenied(mvc, legacy);
        connector = "es";
        try {
            expectManualValidation(mvc, index.replace("\"isCross\":false", "\"isCross\":true"), "cross_unsupported");
            var joined = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(index);
            var root = (com.fasterxml.jackson.databind.node.ObjectNode) joined.at("/calcField/dataset/union/0");
            root.putArray("childrenDs").addObject();
            expectManualValidation(mvc, joined.toString(), "calc_canvas_manual");
            expectDenied(mvc, index.replace("\"originName\":\"ID\"", "\"originName\":\"UNKNOWN\""));
            for (String unlisted : List.of("logs-*", "logs-2025.02"))
                expectDenied(mvc, logs.replace("logs-2025.01", unlisted));
            expectDenied(mvc, logs.replace("@timestamp", "@missing"));
            var savedIndex = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(logs);
            var dataset = (com.fasterxml.jackson.databind.node.ObjectNode) savedIndex.at("/calcField/dataset");
            dataset.put("id", "42");
            savedDataset = JSON.treeToValue(dataset, DatasetGroupInfoDTO.class);
            savedDataset.setNodeType("dataset");
            for (String input : List.of(index, logs, savedIndex.toString(), legacy)) {
                var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(input)).andReturn().getResponse().getContentAsByteArray());
                if (!session.hasNonNull("sessionId")) throw new AssertionError("Elasticsearch index did not open: " + session);
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
            writable.set(false);
            expectDenied(mvc, savedIndex.toString());
        } finally {
            writable.set(true);
            savedDataset = null;
            connector = "mysql";
        }
    }

    private void verifyDialects(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        requests.clear();
        mode.set("unsupported-dialect");
        expectManualValidation(mvc, opening, "calc_dialect_manual");
        mode.set("calc-mysql");
        expectManualValidation(mvc, opening.replace("\"resourceId\":\"11\"", "\"resourceId\":\"\""), "calc_canvas_manual");
        expectManualValidation(mvc, opening.replace("\"type\":\"db\"", "\"type\":\"Excel\""), "calc_canvas_manual");
        mode.set("calc-es-index");
        verifyElasticsearchIndex(mvc, opening);
        mode.set("calc-mysql");
        connector = "warehouse";
        expectManualValidation(mvc, opening.replace("\"isCross\":false", "\"isCross\":true"), "cross_unsupported");
        connector = "mysql";
        var noTables = JSON.readValue(opening, com.fasterxml.jackson.databind.node.ObjectNode.class);
        ((com.fasterxml.jackson.databind.node.ObjectNode) noTables.at("/calcField/dataset")).putArray("union");
        expectManualValidation(mvc, noTables.toString(), "calc_canvas_manual");
        if (!requests.isEmpty()) throw new AssertionError("Unsupported editor scope reached the model");
        verifyPreviewWithoutDialectGuide(mvc, mode, requests, opening);
        record Example(String source, boolean cross, String dialect) {}
        for (var example : List.of(new Example("mysql", false, "mysql"), new Example("mysql", true, "calcite"),
                new Example("API", false, "mysql"), new Example("orders-plugin", false, "calcite"),
                new Example("pg", false, "pg"), new Example("orders-plugin", false, "pg"),
                new Example("warehouse", false, "plugin"))) {
            connector = example.source();
            ordersPlugin.setAiSqlBaseDialect(example.dialect());
            boolean independent = "plugin".equals(example.dialect());
            boolean extract = !independent && !"mysql".equals(example.dialect());
            previewMode = "calc-" + example.dialect();
            mode.set(previewMode);
            requests.clear();
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(opening.replace("\"isCross\":false", "\"isCross\":" + example.cross())
                            .replace("\"Price\"", "\"Order date\"").replace("\"deType\":2,\"extField\":0", "\"deType\":1,\"extField\":0")))
                    .andReturn().getResponse().getContentAsByteArray());
            String path = start(mvc, session, "Return the month of the date");
            var candidate = terminal(mvc, path).at("/result/calcField");
            String expected = extract ? "EXTRACT(MONTH FROM [Order date])" : "MONTH([Order date])";
            if (!"DETAIL_PASS".equals(candidate.path("validation").asText()) || !expected.equals(candidate.path("expression").asText()))
                throw new AssertionError("dialect correction " + candidate);
            String cause = "pg".equals(connector) ? "formula_execution_failed" : "invalid_formula";
            var reasons = new HashSet<String>();
            String date = "";
            for (var message : requests.getLast().path("messages")) {
                if (!"tool".equals(message.path("role").asText())) continue;
                var result = JSON.readTree(message.path("content").asText());
                if (result.has("code")) reasons.add(result.path("code").asText());
                if (result.has("date")) date = result.path("date").asText();
            }
            if (!reasons.contains(cause))
                throw new AssertionError("Expected " + cause + " for the rejected candidate, got " + reasons);
            String system = requests.getFirst().at("/messages/0/content").asText();
            if (!system.contains("read_dialect_guide") || system.contains("FROM_UNIXTIME(") || system.contains("EXTRACT(MONTH"))
                throw new AssertionError("Load date functions only when the author needs them");
            if (!date.contains(extract ? "EXTRACT(MONTH FROM date_column)" : "MONTH(date_column)")
                    || date.contains("TO_CHAR(date_column, 'YYYY-MM')") != "pg".equals(example.dialect())
                    || date.contains("FROM_UNIXTIME(") != "mysql".equals(example.dialect()) || !date.contains("1 至 12")
                    || independent && !PLUGIN_DATE.equals(date))
                throw new AssertionError("Wrong month reference for the calculated field: " + date);
            byte[] apply = JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                    "draftVersion", session.path("draftVersion").asText()));
            var checked = JSON.readTree(mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON)
                    .content(apply)).andReturn().getResponse().getContentAsByteArray());
            if (!candidate.equals(checked.path("calcField"))) throw new AssertionError("Checked month formula changed on application");
            if ("orders-plugin".equals(connector) || independent) {
                ordersPlugin.setAiSqlBaseDialect(null);
                pluginDate = "Revised date reference.";
                try {
                    mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON).content(apply));
                    throw new AssertionError("A withdrawn dialect must invalidate the earlier formula");
                } catch (jakarta.servlet.ServletException changed) {
                    if (!(changed.getCause() instanceof AiErrors.Failure failure) || !"scope_changed".equals(failure.safeCode())) throw changed;
                } finally {
                    ordersPlugin.setAiSqlBaseDialect(example.dialect());
                    pluginDate = PLUGIN_DATE;
                }
            }
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            if (independent) {
                writable.set(false);
                int previousRequests = requests.size();
                try { expectDenied(mvc, opening); }
                finally { writable.set(true); }
                if (requests.size() != previousRequests) throw new AssertionError("A denied canvas reached the model");
            }
        }
        connector = "calendar-plugin";
        previewMode = "calc-date-override";
        mode.set(previewMode);
        for (String base : List.of("pg", "mysql")) {
            requests.clear();
            ordersPlugin.setAiSqlBaseDialect(base);
            String month = base.equals("pg") ? "MONTH([102])" : "EXTRACT(MONTH FROM [102])";
            pluginDate = month.replace("[102]", "date_column");
            var tree = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening.replace("Price", "Order date"));
            ((com.fasterxml.jackson.databind.node.ArrayNode) tree.at("/calcField/dataset/allFields")).addObject()
                    .put("id", "302").put("name", "Previous month").put("deType", 2).put("extField", 2)
                    .put("checked", true).put("originName", month);
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(tree))).andReturn().getResponse().getContentAsByteArray());
            var path = start(mvc, session, "Add the two months");
            var field = terminal(mvc, path).at("/result/calcField");
            if (!"DETAIL_PASS".equals(field.path("validation").asText()) || !(month + " + [302]").equals(field.path("boundExpression").asText()))
                throw new AssertionError("Plugin date override for " + base + " must bind candidate and sibling: " + field);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
        pluginDate = PLUGIN_DATE;
        previewMode = "calc-provider-month";
        mode.set(previewMode);
        ordersPlugin.setAiSqlBaseDialect("pg");
        for (String type : List.of("orders-plugin", "pg")) {
            requests.clear();
            connector = type;
            boolean postgres = "pg".equals(type);
            var editor = (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(opening.replace("Price", "Order date"));
            ((com.fasterxml.jackson.databind.node.ArrayNode) editor.at("/calcField/dataset/allFields")).addObject()
                    .put("id", "302").put("name", "Previous month").put("deType", 2).put("extField", 2)
                    .put("checked", true).put("originName", postgres ? "EXTRACT(MONTH FROM [102])" : "MONTH([102])");
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(editor))).andReturn().getResponse().getContentAsByteArray());
            try {
                var path = start(mvc, session, "Add the two months");
                var field = terminal(mvc, path).at("/result/calcField");
                String expected = postgres ? "INVALID" : "DETAIL_PASS";
                boolean providerVerdict = postgres
                        ? "formula_execution_failed".equals(field.path("reason").asText()) && !field.hasNonNull("boundExpression")
                        : "MONTH([102]) + [302]".equals(field.path("boundExpression").asText());
                if (!expected.equals(field.path("validation").asText()) || !providerVerdict)
                    throw new AssertionError(type + " Provider verdict must determine whether the formula can be applied: " + field);
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        connector = "pg";
        for (var example : Map.of("nested", "preview_permission_denied", "08001", "preview_connection_failed",
                "auth", "preview_authentication_failed", "28P01", "preview_authentication_failed", "timeout", "preview_timeout",
                "42P01", "preview_unavailable").entrySet()) {
            requests.clear();
            mode.set("calc-detail");
            previewMode = "pg-state-" + example.getKey();
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(opening)).andReturn().getResponse().getContentAsByteArray());
            var path = start(mvc, session, "Double the price");
            var field = terminal(mvc, path).at("/result/calcField");
            if (!"PREVIEW_FAILED".equals(field.path("validation").asText())
                    || !example.getValue().equals(field.path("reason").asText()) || field.hasNonNull("boundExpression")
                    || !requests.toString().contains(example.getValue()) || requests.toString().contains("private-driver-value"))
                throw new AssertionError("PostgreSQL preview " + example.getKey() + ": " + field);
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
        connector = "mysql";
        ordersPlugin.setAiSqlBaseDialect("calcite");
        previewMode = "";
    }

    private void verifyPreviewWithoutDialectGuide(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, String opening) throws Exception {
        connector = "orders-plugin";
        ordersPlugin.setAiSqlBaseDialect(null);
        previewMode = "calc-legacy";
        mode.set(previewMode);
        String input = opening.replace("Price", "Order date").replace("\"deType\":2,\"extField\":0", "\"deType\":1,\"extField\":0");
        int previousPreviews = legacyPreviews.get();
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(input))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            String run = start(mvc, session, "Calculate the month of the order date");
            var candidate = terminal(mvc, run).at("/result/calcField");
            if (!"DETAIL_PASS".equals(candidate.path("validation").asText())
                    || !"EXTRACT(MONTH FROM [102])".equals(candidate.path("boundExpression").asText())
                    || legacyPreviews.get() != previousPreviews + 3
                    || !requests.getFirst().at("/messages/0/content").asText().contains("\"dialectReferenceAvailable\":false")
                    || !requests.get(1).toString().contains("formula_execution_failed")
                    || requests.toString().contains("private-driver-value"))
                throw new AssertionError("Expected preview, baseline and correction without a dialect guide: " + candidate);
            assertPrivateBindingAbsent(requests);
            byte[] apply = JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                    "draftVersion", session.path("draftVersion").asText()));
            var checked = JSON.readTree(mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON)
                    .content(apply)).andReturn().getResponse().getContentAsByteArray());
            if (!candidate.equals(checked.path("calcField"))) throw new AssertionError("Validated plugin formula could not be applied");
            writable.set(false);
            try {
                mvc.perform(post(run + "/check-application").contentType(MediaType.APPLICATION_JSON).content(apply));
                throw new AssertionError("Revoked dataset access allowed application of the plugin formula");
            } catch (jakarta.servlet.ServletException revoked) {
                if (!(revoked.getCause() instanceof AiErrors.Failure failure) || !"forbidden".equals(failure.safeCode())) throw revoked;
            } finally { writable.set(true); }
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }

        requests.clear();
        mode.set("calc-invalid");
        previousPreviews = legacyPreviews.get();
        session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(input))
                .andReturn().getResponse().getContentAsByteArray());
        try {
            var candidate = terminal(mvc, start(mvc, session, "Use a missing field")).at("/result/calcField");
            if (!"INVALID".equals(candidate.path("validation").asText()) || candidate.hasNonNull("boundExpression")
                    || legacyPreviews.get() != previousPreviews)
                throw new AssertionError("An unavailable reference reached plugin preview");
        } finally {
            previewMode = "";
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
    }

    private static void expectManualValidation(MockMvc mvc, String opening, String code) throws Exception {
        try {
            mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening));
            throw new AssertionError("Expected " + code);
        } catch (jakarta.servlet.ServletException rejected) {
            if (!(rejected.getCause() instanceof AiErrors.Failure failure) || !code.equals(failure.safeCode())
                    || !("i18n_ai_" + code).equals(failure.getMessageKey())
                    || failure.getCategory() != io.dataease.exception.ErrorCategory.VALIDATION) throw rejected;
        }
    }

    private static void expectDenied(MockMvc mvc, String opening) throws Exception {
        expectDenied(mvc, opening, null);
    }

    private static void expectDenied(MockMvc mvc, String opening, String code) throws Exception {
        try {
            if (mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(opening))
                    .andReturn().getResponse().getStatus() < 400 || code != null) throw new AssertionError("Expected rejection: " + code);
        } catch (jakarta.servlet.ServletException rejected) {
            if (!(rejected.getCause() instanceof AiErrors.Failure failure) || code != null && !code.equals(failure.safeCode())) throw rejected;
        }
    }
}
