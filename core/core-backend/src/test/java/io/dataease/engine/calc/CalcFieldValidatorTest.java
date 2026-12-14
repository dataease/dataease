package io.dataease.engine.calc;

import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;

import static org.junit.Assert.assertThrows;

/**
 * CVE/CWE-89 回归：计算字段公式只允许字段/参数引用、字面量、算术运算和函数白名单，
 * 任何子查询、SQL 关键字、注释、分号或未授权函数都不得进入 SQL。
 */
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
    public void allowsWhitelistedFunctionsAndLiterals() {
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
    public void allowsNonWhitelistedSafeFunctions() {
        // 黑名单模式：白名单之外的安全函数应放行，仅拦截危险函数。
        assertValid("IFNULL([1], 0)");
        assertValid("DATE_FORMAT('2024-01-01', '%Y-%m-%d')");
        assertValid("NULLIF([1], 0)");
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
