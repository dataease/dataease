package io.dataease.dataset.utils;

import org.apache.calcite.config.Lex;
import org.apache.calcite.sql.parser.SqlParser;

/**
 * SQL Server N 字面量掩码回归夹具。
 * 覆盖普通字符串、转义单引号、注释、小写 n、多字面量、占位符冲突和合法 N 字面量，
 * 直接验证 SqlUtils.maskSqlServerNvarchar / restoreSqlServerNvarchar / addSchemaChecked。
 */
public class SqlUtilsNvarcharMaskRegression {

    private static final SqlParser.Config CONFIG =
            SqlParser.config().withLex(Lex.JAVA).withIdentifierMaxLength(256);

    public static void main(String[] args) throws Exception {
        // 普通字符串中的 N' 不能被掩码。
        assertNoMask("SELECT 'JOHN''S' AS name FROM customers");
        assertNoMask("SELECT 'JOHN' AS name, 'EAST' AS region FROM customers");
        assertNoMask("SELECT 'Alice' AS name FROM customers");
        // 注释里的 N' 不能被掩码。
        assertNoMask("SELECT 'JOHN' AS name FROM customers -- N'中文'");
        assertNoMask("SELECT 'JOHN' AS name /* N'中文' */ FROM customers");
        // 反引号/方括号标识符里的 N' 不能被掩码（仅验证掩码，不要求 Calcite 解析该方言写法）。
        assertNoMaskOnly("SELECT `N'中文` AS name FROM customers");
        assertNoMaskOnly("SELECT [N'中文] AS name FROM customers");

        // 独立 N/n 字面量必须被掩码并原样恢复。
        assertMask("SELECT N'中文' AS name FROM customers", "N'中文'");
        assertMask("SELECT n'abc' AS name FROM customers", "n'abc'");
        assertMask("SELECT N'JOHN''S' AS name FROM customers", "N'JOHN''S'");
        assertMask("SELECT * FROM t WHERE a = N'甲' AND b = n'乙'", "N'甲'", "n'乙'");

        // 占位符与用户原始字符串冲突时自动加长，普通字符串不被误还原。
        assertMask("SELECT N'中文' AS name, '__DE_NVARCHAR_0__' AS x FROM customers", "N'中文'");

        // 未闭合的 N'... 不应掩码，让 Calcite 报原始语法错误。
        SqlUtils.NvarcharMask unclosed = SqlUtils.maskSqlServerNvarchar("SELECT N'abc AS name FROM customers");
        assertEquals("SELECT N'abc AS name FROM customers", unclosed.sql(), "unclosed N literal must not be masked");

        // addSchemaChecked 端到端：N 字面量去掉前缀后恢复为普通字符串，schema 正常添加。
        String rendered = SqlUtils.addSchemaChecked("SELECT N'中文' AS name FROM customers", "TEST");
        assertContains(rendered, "'中文'", "restored plain literal");
        assertNotContains(rendered, "N'中文'", "final SQL must not keep N prefix");
        assertContains(rendered, "TEST", "schema qualified");

        System.out.println("PASS: sql server nvarchar mask and restore");
    }

    private static void assertNoMask(String sql) throws Exception {
        SqlUtils.NvarcharMask mask = SqlUtils.maskSqlServerNvarchar(sql);
        assertEquals(sql, mask.sql(), "ordinary SQL must not be masked");
        assertEquals(0, mask.literals().size(), "no literals expected");
        parse(mask.sql());
        SqlUtils.addSchemaChecked(sql, "TEST");
    }

    private static void assertNoMaskOnly(String sql) {
        SqlUtils.NvarcharMask mask = SqlUtils.maskSqlServerNvarchar(sql);
        assertEquals(sql, mask.sql(), "ordinary SQL must not be masked");
        assertEquals(0, mask.literals().size(), "no literals expected");
    }

    private static void assertMask(String sql, String... expectedLiterals) throws Exception {
        SqlUtils.NvarcharMask mask = SqlUtils.maskSqlServerNvarchar(sql);
        assertEquals(expectedLiterals.length, mask.literals().size(), "literal count");
        for (int i = 0; i < expectedLiterals.length; i++) {
            assertEquals(expectedLiterals[i], mask.literals().get(i), "literal " + i);
        }
        String parsed = parse(mask.sql());
        String restored = SqlUtils.restoreSqlServerNvarchar(parsed, mask);
        for (String literal : expectedLiterals) {
            assertContains(restored, plainLiteral(literal), "restored plain literal");
            assertNotContains(restored, literal, "restored SQL must not keep N prefix");
        }
        String checked = SqlUtils.addSchemaChecked(sql, "TEST");
        for (String literal : expectedLiterals) {
            assertContains(checked, plainLiteral(literal), "restored plain literal through addSchemaChecked");
            assertNotContains(checked, literal, "addSchemaChecked result must not keep N prefix");
        }
    }

    private static String plainLiteral(String literal) {
        return literal.length() >= 2 && (literal.charAt(0) == 'N' || literal.charAt(0) == 'n')
                ? literal.substring(1) : literal;
    }

    private static String parse(String sql) throws Exception {
        return SqlParser.create(sql, CONFIG).parseStmt().toString();
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected <" + expected + ">, got <" + actual + ">");
        }
    }

    private static void assertContains(String text, String expected, String message) {
        if (text == null || !text.contains(expected)) {
            throw new AssertionError(message + ": <" + text + "> does not contain <" + expected + ">");
        }
    }

    private static void assertNotContains(String text, String unexpected, String message) {
        if (text != null && text.contains(unexpected)) {
            throw new AssertionError(message + ": <" + text + "> should not contain <" + unexpected + ">");
        }
    }
}
