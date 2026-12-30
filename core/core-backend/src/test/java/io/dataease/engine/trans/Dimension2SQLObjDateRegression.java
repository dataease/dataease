package io.dataease.engine.trans;

import io.dataease.constant.DeTypeConstants;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import org.apache.calcite.config.Lex;
import org.apache.calcite.sql.parser.SqlParser;
import org.apache.calcite.sql.dialect.PostgresqlSqlDialect;

/**
 * 日期维度格式化回归。
 * Kingbase 没有可用的 TO_CHAR(date, varchar) 重载，且 TIMESTAMP 类型会被解析成 rowversion；
 * 因此 Kingbase 的 date/time 用 DE_STR_TO_DATE(CONCAT(...)) 转成时间后再格式化，
 * 并用 CASE WHEN ... IS NULL THEN NULL ELSE ... END 保留 NULL 语义。
 */
public class Dimension2SQLObjDateRegression {

    public static void main(String[] args) throws Exception {
        assertKingbaseDateWrapped();
        assertKingbaseExtractedDateWrapped();
        assertKingbaseTimeWrapped();
        assertPgNotWrapped();
        assertSqlServerNoTimestampCast();
        System.out.println("PASS: dimension date format preserves NULL and avoids TO_CHAR(date, varchar)");
    }

    private static void assertKingbaseDateWrapped() throws Exception {
        SQLObj obj = getXFields("date", false, "kingbase", null);
        assertEquals(
                "CASE WHEN `col` IS NULL THEN NULL ELSE DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(`col`, ' 00:00:00'),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd') END",
                obj.getFieldName(), "kingbase date expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "CASE WHEN \"col\" IS NULL THEN NULL ELSE TO_CHAR(TO_TIMESTAMP(concat(col, ' 00:00:00')", "date column must keep NULL via CASE WHEN");
        assertNotContains(obj.getFieldName(), "CAST(`col` AS TIMESTAMP)", "kingbase must not use CAST AS TIMESTAMP");
    }

    private static void assertKingbaseExtractedDateWrapped() throws Exception {
        SQLObj obj = getXFields("date", false, "kingbase", DeTypeConstants.DE_TIME);
        assertEquals(
                "CASE WHEN `col` IS NULL THEN NULL ELSE DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(`col`, ' 00:00:00'),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd') END",
                obj.getFieldName(), "kingbase extracted date expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "CASE WHEN \"col\" IS NULL THEN NULL ELSE TO_CHAR(TO_TIMESTAMP(concat(col, ' 00:00:00')", "extracted date column must keep NULL via CASE WHEN");
    }

    private static void assertKingbaseTimeWrapped() throws Exception {
        ChartViewFieldDTO field = new ChartViewFieldDTO();
        field.setDeType(DeTypeConstants.DE_TIME);
        field.setDeExtractType(DeTypeConstants.DE_TIME);
        field.setType("time");
        field.setDateStyle("H_m_s");
        field.setDatePattern("date_sub");
        SQLObj obj = Dimension2SQLObj.getXFields(field, "`col`", "f_ax_1", false, "kingbase");
        assertEquals(
                "CASE WHEN `col` IS NULL THEN NULL ELSE DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT('1970-01-01 ', `col`),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','HH:mm:ss') END",
                obj.getFieldName(), "kingbase time expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "CASE WHEN \"col\" IS NULL THEN NULL ELSE TO_CHAR(TO_TIMESTAMP(concat('1970-01-01 ', col)", "time column must keep NULL via CASE WHEN");
    }

    private static void assertPgNotWrapped() {
        SQLObj obj = getXFields("date", false, "pg", DeTypeConstants.DE_TIME);
        assertEquals(
                "DE_CAST_DATE_FORMAT(`col`,'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "pg date expression should not be wrapped");
        assertNotContains(obj.getFieldName(), "TIMESTAMP", "pg must not use explicit TIMESTAMP cast");
    }

    private static void assertSqlServerNoTimestampCast() {
        SQLObj obj = getXFields("date", true, "sqlServer", DeTypeConstants.DE_TIME);
        assertEquals(
                "DE_CAST_DATE_FORMAT(`col`,'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "sql server date expression must not cast to TIMESTAMP");
        assertNotContains(obj.getFieldName(), "TIMESTAMP", "sql server must not use TIMESTAMP type");
    }

    private static SQLObj getXFields(String type, boolean isCross, String dsType, Integer deExtractType) {
        ChartViewFieldDTO field = new ChartViewFieldDTO();
        field.setDeType(DeTypeConstants.DE_TIME);
        field.setDeExtractType(deExtractType);
        field.setType(type);
        field.setDateStyle("y_M_d");
        field.setDatePattern("date_sub");
        return Dimension2SQLObj.getXFields(field, "`col`", "f_ax_1", isCross, dsType);
    }

    private static String toPostgres(String sql) throws Exception {
        var config = SqlParser.config().withLex(Lex.JAVA).withIdentifierMaxLength(256);
        var node = SqlParser.create(sql, config).parseStmt();
        return node.toSqlString(PostgresqlSqlDialect.DEFAULT).getSql();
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
