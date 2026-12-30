package io.dataease.engine.calc;

import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.dao.auto.repo.CoreDatasetTableFieldRepository;
import io.dataease.dataset.manage.DatasetQueryManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.manage.DatasetTableFieldManage;
import io.dataease.engine.trans.Table2SQLObj;
import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.i18n.Translator;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 手写和助手公式都必须在展开前确认表达式边界、引用范围和危险调用。 */
public class CalcFieldValidatorTest {

    private static final Set<String> FIELD_IDS = Set.of("1", "2");
    private static final Set<String> PARAM_IDS = Set.of("params_1");

    @Before
    public void setUp() {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("i18n_sql_invalid", Locale.ROOT, "invalid sql");
        ReflectionTestUtils.setField(Translator.class, "messageSource", messageSource);
    }

    private void assertValid(String expression) {
        CalcFieldValidator.validate(expression, FIELD_IDS, PARAM_IDS);
    }

    private void assertInvalid(String expression) {
        assertThrows(expression, DEException.class, () -> CalcFieldValidator.validate(expression, FIELD_IDS, PARAM_IDS));
    }

    @Test
    public void allowsFieldReferencesAndArithmetic() {
        assertValid("[1]");
        assertValid("[1] + [2] * 2");
        assertValid("([1] - [2]) / 2");
        assertValid("-[1]");
    }

    @Test
    public void allowsFunctionsAndLiterals() {
        assertValid("SUM([1])");
        assertValid("ROUND([1], 2)");
        assertValid("ABS(-1)");
        assertValid("CONCAT('a', 'b')");
        assertValid("COALESCE([1], 0)");
        assertValid("'text literal'");
        assertValid("12.5");
    }

    @Test
    public void allowsDeclaredParameterReferences() {
        assertValid("[params_1] * [1]");
    }

    @Test
    public void allowsCaseWhenAndIfComparisons() {
        assertValid("CASE WHEN [1] > 100 THEN '大单' ELSE '普通' END");
        assertValid("IF([1] > 100, 1, 0)");
        assertValid("CASE WHEN [1] >= 100 AND [1] < 200 THEN '中' ELSE '其他' END");
    }

    @Test
    public void rejectsSubqueriesInCaseAndIfConditions() {
        assertInvalid("CASE WHEN (SELECT 1) > 0 THEN 1 ELSE 0 END");
        assertInvalid("IF((SELECT 1) > 0, 1, 0)");
        assertInvalid("IF(SLEEP(1) > 0, 1, 0)");
    }

    @Test
    public void rejectsSubqueries() {
        assertInvalid("(SELECT SLEEP(0.05))");
        assertInvalid("CONCAT(1,(SELECT SLEEP(0.05)))");
        assertInvalid("IF((SELECT ASCII(SUBSTRING((select pwd from per_user where id=1),1,1)))>77,SLEEP(0.05),0)");
    }

    @Test
    public void rejectsSqlKeywordsAndStatements() {
        assertInvalid("1; DROP TABLE t");
        assertInvalid("1 UNION SELECT pwd FROM per_user");
        assertInvalid("1 AND 1=1");
        assertInvalid("1=1");
        assertInvalid("1 OR SLEEP(1)");
    }

    @Test
    public void rejectsComments() {
        assertInvalid("1-- comment");
        assertInvalid("1 # comment");
        assertInvalid("/* comment */ 1");
    }

    @Test
    public void defersFunctionCompatibilityToTheEngine() {
        assertValid("RAND() > 0.5");
        assertValid("CAST([1] AS TIMESTAMP WITH TIME ZONE)");
        assertValid("[1]::numeric(18, 4)");
    }

    @Test
    public void preservesNativeFunctionArgumentsForTheEngine() {
        for (String formula : List.of(
                "TIMESTAMPDIFF(HOUR, [1], [2])", "TIMESTAMPDIFF(MONTH, [1], [2])",
                "TIMESTAMPDIFF(DAY, [1], [2])", "TIMESTAMPDIFF(SQL_TSI_DAY, [1], [2])",
                "TIMESTAMPDIFF(MILLISECOND, [1], [2])",
                "TIMESTAMPADD(DAY, 1, [1])", "TIMESTAMPADD(HOUR, 1, [1])",
                "DATEDIFF(HOUR, [1], [2])", "DATEDIFF(DAY, [1], [2])",
                "DATEADD(DAY, 1, [1])", "DATEADD(HOUR, 1, [1])", "DATEADD(DAY, 30, [1])",
                "DATEPART(MONTH, [1])", "DATENAME(WEEKDAY, [1])", "DATEDIFF_BIG(SECOND, [1], [2])",
                "DATETRUNC(MONTH, [1])", "DATE_BUCKET(MONTH, 1, [1])",
                "DATE_PART(MINUTE, [1])", "DATE_TRUNC(MONTH, [1])", "TIMESTAMP_DIFF([2], [1], DAY)",
                "CONVERT(INT, [1])", "CONVERT(DATE, [1])", "CONVERT([1], SIGNED)", "CONVERT([1], CHAR)",
                "ISJSON([1], OBJECT)", "ISJSON([1], ARRAY)", "NORMALIZE([1], NFC)", "NORMALIZE([1], NFD)",
                "vendor_fn([1], Custom_Mode, [params_1])")) {
            assertEquals(formula, CalcFieldValidator.bind(formula, id -> id));
            assertValid(formula);
        }
    }

    @Test
    public void bindsOnlyBracketedReferencesInsideNestedNativeFunctions() {
        var ids = Map.of("开始", "1", "结束", "2", "间隔", "params_1");
        String source = "SUM(CASE WHEN timestampdiff(hOuR, DATEADD(DAY, [间隔], [开始]), [结束]) > 0\n"
                + "  THEN CONVERT([间隔], SIGNED) ELSE 0 END)";
        String bound = CalcFieldValidator.bind(source, ids::get);
        assertEquals("SUM(CASE WHEN timestampdiff(hOuR, DATEADD(DAY, [params_1], [1]), [2]) > 0\n"
                + "  THEN CONVERT([params_1], SIGNED) ELSE 0 END)", bound);
        assertValid(bound);
        assertInvalid("TIMESTAMPDIFF(HOUR, [1], [999])");
        assertInvalid("DATEADD(DAY, [params_unknown], [1])");
    }

    @Test
    public void rejectsUnboundValuesAndInternalAliasesInNativeFunctions() {
        for (String formula : List.of(
                "HOUR + [1]", "SUM(raw_column)", "SUM(HOUR)", "COALESCE([1], SUM(HOUR))",
                "vendor_fn(Unit_A, Unit_B)",
                "DATEADD(HOUR + 1, 1, [1])", "COALESCE([1], raw_column * 2)",
                "CASE WHEN [1] > 0 THEN HOUR ELSE 0 END",
                "vendor_fn(f_abc123, [1])", "vendor_fn([1], T_A_0)", "vendor_fn([1], F_ax_0, [2])",
                "vendor_fn([1], s_a_11)", "vendor_fn(S_a_123, [2])")) {
            assertInvalid(formula);
        }
        assertValid("vendor_fn([1], S_A_MODE)");
    }

    @Test
    public void preservesTheFormulaWhenBindingVisibleFieldsAndParameters() {
        var ids = Map.of("支付状态", "1", "单价（文本，元）", "2", "折扣", "params_1");
        String source = "IF([支付状态] LIKE '%取消%', 0,\n  round(CAST([单价（文本，元）] AS DECIMAL(18,4)) * [折扣],2))";
        String bound = CalcFieldValidator.bind(source, ids::get);
        assertEquals("IF([1] LIKE '%取消%', 0,\n  round(CAST([2] AS DECIMAL(18,4)) * [params_1],2))", bound);
        assertValid(bound);
        assertValid("CASE WHEN [1] IS NULL OR [1] IN ('A', 'B') THEN 0 WHEN [2] BETWEEN 1 AND 5 THEN [2] END");
        assertValid("CASE WHEN [1] NOT LIKE 'A%' AND [2] IS NOT NULL THEN [2] ELSE 0 END");
        String amount = "IF([支付状态] LIKE '%取消%', 0, GREATEST(0, ROUND(CAST([单价（文本，元）] AS DECIMAL(18,2)) * [折扣], 2)))";
        assertValid(CalcFieldValidator.bind(amount, ids::get));
    }

    @Test
    public void rejectsUnboundColumnsAndExtraQueryStructure() {
        for (String formula : List.of("raw_column + [1]", "[1] + raw_column", "[1], [2]", "[1] AS renamed",
                "[1] FROM orders", "CASE WHEN [1] IN (SELECT 1) THEN 1 END", "IF([1] LIKE 'A%', [999], 0)",
                "COALESCE([1], nextval('seq'))", "CAST([1] AS SlEeP(1))", "[1] /* comment */", "[1]-- 2",
                "-NEXT VALUE FOR test_sequence", "[1]2", "CASE WHEN [1] > 0 THEN ".repeat(17) + "0" + " END".repeat(17),
                "schema.custom([1])", "quoted([1], \"hidden\")", "[1] + ?", "1; SELECT 1")) {
            assertThrows(formula, IllegalArgumentException.class,
                    () -> CalcFieldValidator.bind(formula, id -> FIELD_IDS.contains(id) ? id : null));
        }
    }

    @Test
    public void checksNestedArgumentsAgainstTheEntireProjectionBeforeExecuting() {
        var input = new DatasetTableFieldDTO();
        input.setId(1L);
        input.setExtField(0);
        input.setDataeaseName("f_input");
        var hidden = new DatasetTableFieldDTO();
        hidden.setDataeaseName("Secret");
        var calculated = new DatasetTableFieldDTO();
        calculated.setId(2L);
        calculated.setExtField(2);
        calculated.setOriginName("vendor_fn([1], Mode)");
        var total = new DatasetTableFieldDTO();
        total.setId(3L);
        total.setExtField(2);
        total.setOriginName("SUM([2])");
        var visible = List.of(input, calculated, total);
        var source = new DatasourceSchemaDTO();
        source.setType("mysql");
        var meta = new SQLMeta();
        Table2SQLObj.datasetTable(meta, "SELECT 1 AS f_input, 2 AS Secret", true,
                Map.of("field", List.of(input, hidden), "projectedColumns", List.of("f_input", "Secret"),
                        "dsMap", Map.of(11L, source)));
        assertTrue(Utils.isAggregateCalcField(total, visible));
        assertFalse(Utils.isAggregateCalcField(calculated, visible));
        assertEquals("SUM((vendor_fn(t_a_0.`f_input`, Mode)))",
                Utils.calcFieldRegex(total, meta.getTable(), visible, true, null, null, null));
        // A later change to a DTO or a permission filter must not hide an SQL output name.
        hidden.setDataeaseName("renamed");
        calculated.setOriginName("vendor_fn([1], sEcReT)");
        assertThrows(DEException.class, () -> Utils.calcFieldRegex(total, meta.getTable(), visible, true, null, null, null));
        calculated.setOriginName("vendor_fn([1], Mode) + Mode");
        assertThrows(DEException.class, () -> Utils.calcFieldRegex(total, meta.getTable(), visible, true, null, null, null));
    }

    @Test
    public void checksActualOutputNamesAndPreservesTheLegacyErrorCode() {
        var column = new DatasetTableFieldDTO();
        column.setOriginName("mode");
        column.setDataeaseName("f_a");
        var map = new HashMap<String, Object>();
        map.put("field", List.of(column));
        map.put("projectedColumns", List.of("mode"));
        Table2SQLObj.validateArguments(map, Set.of("INTEGER"));
        var conflict = assertThrows(DEException.class, () -> Table2SQLObj.validateArguments(map, Set.of("MODE")));
        assertEquals(40001, conflict.getCode());
        assertEquals(ErrorCategory.VALIDATION, conflict.getCategory());
        assertEquals("i18n_sql_invalid", conflict.getMessageKey());
        map.put("projectedColumns", List.of("f_a"));
        Table2SQLObj.validateArguments(map, Set.of("MODE"));
    }

    @Test
    public void keepsStrictColumnChecksWhenTheProjectionIsUnknown() {
        var field = new DatasetTableFieldDTO();
        field.setId(1L);
        field.setExtField(2);
        field.setOriginName("vendor_fn(1, Mode)");
        var source = new DatasourceSchemaDTO();
        var meta = new SQLMeta();
        var column = new DatasetTableFieldDTO();
        column.setDataeaseName("f_a");
        source.setType("mysql");
        for (var names : List.of(List.of(), List.of(" "), List.of("*"), List.of("f_a", "extra"))) {
            Table2SQLObj.datasetTable(meta, "SELECT 1 AS f_a", false, Map.of("field", List.of(column),
                    "dsMap", Map.of(11L, source), "projectedColumns", names));
            assertThrows(DEException.class, () ->
                    Utils.calcFieldRegex(field, meta.getTable(), List.of(field), false, null, null, null));
        }
    }

    @Test
    public void checksTheProjectionWhenSavingAChartFieldWithoutPreview() throws Exception {
        var manage = new DatasetTableFieldManage(null);
        ReflectionTestUtils.setField(manage, "transactionManager", mock(PlatformTransactionManager.class));
        var query = mock(DatasetQueryManage.class);
        var compiler = mock(DatasetSQLManage.class);
        ReflectionTestUtils.setField(manage, "datasetQueryManage", query);
        ReflectionTestUtils.setField(manage, "datasetSQLManage", compiler);
        ReflectionTestUtils.setField(manage, "coreDatasetTableFieldRepository", mock(CoreDatasetTableFieldRepository.class));
        var field = new DatasetTableFieldDTO();
        field.setId(3L);
        field.setName("duration");
        field.setChartId(7L);
        field.setDatasetGroupId(5L);
        field.setExtField(2);
        field.setOriginName("ABS(1)");
        manage.chartFieldSave(field);
        verifyNoInteractions(query, compiler);

        var dataset = new DatasetGroupInfoDTO();
        var source = new DatasourceSchemaDTO();
        source.setType("h2");
        var column = new DatasetTableFieldDTO();
        column.setDataeaseName("Mode");
        when(query.getDatasetGroupInfoDTO(5L, null)).thenReturn(dataset);
        var compiled = new HashMap<String, Object>();
        compiled.put("field", List.of(column));
        compiled.put("dsMap", Map.of(11L, source));
        compiled.put("projectedColumns", List.of("Mode"));
        when(compiler.getUnionSQLForEdit(dataset, null)).thenReturn(compiled);
        field.setOriginName("vendor_fn(1, MODE)");
        assertThrows(DEException.class, () -> manage.chartFieldSave(field));
        field.setDatasetGroupId(5L);
        assertThrows(DEException.class, () -> manage.chartFieldSave(field));
        column.setDataeaseName("f_input");
        source.setType("plugin");
        assertThrows(DEException.class, () -> manage.chartFieldSave(field));
        compiled.put("projectedColumns", List.of("f_input"));
        assertEquals(field, manage.chartFieldSave(field));
    }

    @Test
    public void checksOnlyReachableChartDependenciesBeforeSaving() throws Exception {
        var nested = new DatasetTableFieldDTO();
        nested.setId(7L);
        nested.setExtField(2);
        nested.setOriginName("vendor_fn([params_1], Mode)");
        var parameter = new CalParam();
        parameter.setId("params_1");
        parameter.setValue("1");
        nested.setParams(List.of(parameter));
        var candidate = new DatasetTableFieldDTO();
        candidate.setId(8L);
        candidate.setExtField(2);
        candidate.setName("total");
        candidate.setChartId(10L);
        candidate.setDatasetGroupId(5L);
        candidate.setOriginName("[7] + [7]");
        var manage = new DatasetTableFieldManage(null) {
            @Override public List<DatasetTableFieldDTO> getChartCalcFields(Long chartId) {
                return List.of(nested);
            }
        };
        var query = mock(DatasetQueryManage.class);
        var compiler = mock(DatasetSQLManage.class);
        var repository = mock(CoreDatasetTableFieldRepository.class);
        ReflectionTestUtils.setField(manage, "transactionManager", mock(PlatformTransactionManager.class));
        ReflectionTestUtils.setField(manage, "datasetQueryManage", query);
        ReflectionTestUtils.setField(manage, "datasetSQLManage", compiler);
        ReflectionTestUtils.setField(manage, "coreDatasetTableFieldRepository", repository);
        var dataset = new DatasetGroupInfoDTO();
        when(query.getDatasetGroupInfoDTO(5L, null)).thenReturn(dataset);
        when(compiler.getUnionSQLForEdit(dataset, null)).thenReturn(
                Map.of("field", List.of(new DatasetTableFieldDTO()), "projectedColumns", List.of("mode")));
        assertThrows(Table2SQLObj.ArgumentConflict.class, () -> manage.chartFieldSave(candidate));
        verify(compiler).getUnionSQLForEdit(dataset, null);
        nested.setOriginName("[8] + 1");
        assertThrows(DEException.class, () -> manage.chartFieldSave(candidate));
        candidate.setOriginName("[params_1]");
        assertThrows(DEException.class, () -> manage.chartFieldSave(candidate));
        candidate.setOriginName("ABS(1)");
        assertEquals(candidate, manage.chartFieldSave(candidate));
        verify(query).getDatasetGroupInfoDTO(5L, null);
    }

    @Test
    public void followsSignedFieldAndParameterReferencesAndPreservesLiteralText() {
        assertFalse(CalcFieldValidator.BOUND_REFERENCE.matcher("[display name] [params_] [123456789012345678901]").find());
        var parameter = new CalParam();
        parameter.setId("params_-12345678901234567890");
        parameter.setValue("42");
        var nested = new DatasetTableFieldDTO();
        nested.setId(-7L);
        nested.setExtField(2);
        nested.setParams(List.of(parameter));
        nested.setOriginName("vendor_fn([" + parameter.getId() + "], Mode)");
        var label = new DatasetTableFieldDTO();
        label.setId(8L);
        label.setExtField(2);
        label.setOriginName("CONCAT('value -7 = ', [-7])");

        assertEquals(Set.of("MODE"), Utils.collectCalcArguments(label, List.of(nested)));
        var meta = new SQLMeta();
        Table2SQLObj.datasetTable(meta, "SELECT 1 AS f_a", true,
                Map.of("field", List.of(new DatasetTableFieldDTO()), "projectedColumns", List.of("f_a")));
        assertEquals("CONCAT('value -7 = ', (vendor_fn(42, Mode)))", Utils.calcFieldRegex(label, meta.getTable(),
                List.of(label, nested), true, null, Map.of(parameter.getId(), parameter.getValue()), null));
    }

    @Test
    public void scopesParametersToEachStoredFormulaAndPreservesChartOverrides() {
        var field = new DatasetTableFieldDTO();
        field.setId(1L);
        field.setExtField(2);
        field.setOriginName("100-[params_1]");
        var param = new CalParam();
        param.setId("params_1");
        param.setValue("1");
        field.setParams(List.of(param));
        var other = new DatasetTableFieldDTO();
        other.setId(2L);
        other.setExtField(2);
        var fields = List.of(field, other);
        var params = Map.of("params_1", "-2");
        // A chart may override a declared value, but a sibling cannot use the parameter directly.
        other.setOriginName("[1] * 2");
        assertEquals("(100-(-2)) * 2", Utils.calcFieldRegex(other, new SQLObj(), fields, true, null, params, null));
        other.setOriginName("[params_1] * 2");
        assertThrows(DEException.class, () -> Utils.calcFieldRegex(other, new SQLObj(), fields, true, null, params, null));

        var stored = new DatasetTableFieldDTO();
        stored.setId(1L);
        stored.setOriginName("raw_column");
        assertThrows(DEException.class, () ->
                Utils.calcFieldRegex(field, new SQLObj(), List.of(stored), true, null, params, null));
    }

    @Test
    public void rejectsDangerousFunctions() {
        assertInvalid("SLEEP(1)");
        assertInvalid("BENCHMARK(1000000, MD5(1))");
        assertInvalid("LOAD_FILE('/etc/passwd')");
        assertInvalid("PG_SLEEP(1)");
        assertInvalid("EXTRACTVALUE(1, 'x')");
    }

    @Test
    public void rejectsUnknownReferences() {
        assertInvalid("[999]");
        assertInvalid("[params_unknown]");
        assertInvalid("[1] + [not_a_ref]");
    }

    @Test
    public void rejectsBlankExpression() {
        assertThrows(DEException.class, () -> CalcFieldValidator.validate("", FIELD_IDS, PARAM_IDS));
        assertThrows(DEException.class, () -> CalcFieldValidator.validate(null, FIELD_IDS, PARAM_IDS));
    }

    @Test
    public void rejectsOverlongExpression() {
        assertInvalid("'" + String.join("", Collections.nCopies(2100, "a")) + "'");
    }
}
