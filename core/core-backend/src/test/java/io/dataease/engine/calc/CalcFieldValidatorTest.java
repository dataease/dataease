package io.dataease.engine.calc;

import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.i18n.Translator;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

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
        assertThrows(DEException.class, () -> CalcFieldValidator.validate(expression, FIELD_IDS, PARAM_IDS));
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
