package io.dataease.engine.trans;

import io.dataease.constant.DeTypeConstants;
import io.dataease.extensions.datasource.model.SQLObj;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import org.apache.calcite.config.Lex;
import org.apache.calcite.sql.parser.SqlParser;
import org.apache.calcite.sql.dialect.PostgresqlSqlDialect;

/**
 * 跨源日期维度格式化回归。
 * PostgreSQL 没有 TO_CHAR(date, varchar) 重载；原始日期列直接 DE_DATE_FORMAT 会译成
 * TO_CHAR(date_col, '...') 导致执行失败。修复后跨源 date/time 先转 TIMESTAMP 再格式化。
 */
public class Dimension2SQLObjDateRegression {

    public static void main(String[] args) throws Exception {
        assertCrossDateWrapped();
        assertCrossTimestampDirect();
        assertDirectUnchanged();
        assertPostgresDateWrapped();
        assertPostgresExtractedDateWrapped();
        System.out.println("PASS: dimension date format avoids TO_CHAR(date, varchar)");
    }

    private static void assertCrossDateWrapped() throws Exception {
        SQLObj obj = getXFields("date", true);
        assertEquals(
                "DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(`col`, ' 00:00:00'),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "cross date expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "TO_TIMESTAMP(concat(", "date column must be converted to timestamp before TO_CHAR");
    }

    private static void assertCrossTimestampDirect() throws Exception {
        SQLObj obj = getXFields("timestamp", true);
        assertEquals(
                "DE_CAST_DATE_FORMAT(`col`,'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "cross timestamp expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "TO_CHAR(\"col\", 'YYYY-MM-DD')", "timestamp column keeps direct TO_CHAR");
    }

    private static void assertDirectUnchanged() throws Exception {
        SQLObj obj = getXFields("date", false, null);
        assertEquals("DE_DATE_FORMAT(`col`,'yyyy-MM-dd')", obj.getFieldName(), "non-cross non-pg date expression");
    }

    private static void assertPostgresDateWrapped() throws Exception {
        SQLObj obj = getXFields("date", false, "pg", null);
        assertEquals(
                "DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(`col`, ' 00:00:00'),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "non-cross postgres date expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "TO_TIMESTAMP(concat(", "postgres date column must be converted to timestamp before TO_CHAR");
    }

    private static void assertPostgresExtractedDateWrapped() throws Exception {
        SQLObj obj = getXFields("date", false, "pg", DeTypeConstants.DE_TIME);
        assertEquals(
                "DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(`col`, ' 00:00:00'),'yyyy-MM-dd HH:mm:ss'),'yyyy-MM-dd HH:mm:ss','yyyy-MM-dd')",
                obj.getFieldName(), "non-cross postgres extracted date expression");
        String pg = toPostgres("SELECT " + obj.getFieldName() + " AS x FROM t");
        assertContains(pg, "TO_TIMESTAMP(concat(", "extracted postgres date column must be converted to timestamp before TO_CHAR");
    }

    private static SQLObj getXFields(String type, boolean isCross) {
        return getXFields(type, isCross, null, null);
    }

    private static SQLObj getXFields(String type, boolean isCross, String dsType) {
        return getXFields(type, isCross, dsType, null);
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
}
