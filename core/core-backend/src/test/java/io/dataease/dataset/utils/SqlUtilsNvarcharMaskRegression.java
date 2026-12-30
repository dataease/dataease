package io.dataease.dataset.utils;

import org.apache.calcite.sql.parser.SqlParseException;

/**
 * 验证自定义 SQL 添加 schema 时保留普通字符串和带引号的标识符。
 */
public class SqlUtilsNvarcharMaskRegression {

    private static final String SCHEMA = "TEST";

    public static void main(String[] args) throws SqlParseException {
        assertQualified("SELECT 'JOHN''S' AS name FROM customers", "'JOHN''S'");
        assertQualified("SELECT 'JOHN' AS name, 'EAST' AS region FROM customers", "'JOHN'", "'EAST'");
        assertQualified("SELECT 'N''text' AS name FROM customers", "'N''text'");
        assertQualified("SELECT 'JOHN' AS name FROM customers -- N'中文'", "'JOHN'");
        assertQualified("SELECT 'JOHN' AS name /* N'中文' */ FROM customers", "'JOHN'");
        assertQualified("SELECT `N'column` AS name FROM customers", "`N'column`");
        assertQualified("SELECT '__DE_NVARCHAR_0__' AS name FROM customers", "'__DE_NVARCHAR_0__'");
        assertParseFailure("SELECT N'abc AS name FROM customers");

        System.out.println("PASS: custom SQL schema qualification");
    }

    private static void assertQualified(String sql, String... expectedFragments) throws SqlParseException {
        String rendered = SqlUtils.addSchemaChecked(sql, SCHEMA);
        assertContains(rendered, "`" + SCHEMA + "`.`customers`");
        for (String fragment : expectedFragments) {
            assertContains(rendered, fragment);
        }
    }

    private static void assertParseFailure(String sql) {
        try {
            SqlUtils.addSchemaChecked(sql, SCHEMA);
            throw new AssertionError("Expected a parse error for unterminated string");
        } catch (SqlParseException expected) {
            // 解析异常由 addSchemaChecked 传给调用方。
        }
    }

    private static void assertContains(String text, String expected) {
        if (!text.contains(expected)) {
            throw new AssertionError("Expected SQL fragment <" + expected + "> in <" + text + ">");
        }
    }
}
