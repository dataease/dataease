import io.dataease.engine.trans.ExtWhere2Str;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 仪表板日期范围过滤的方言回归：Oracle 的 DATE 携带时分秒，按天截断会丢弃用户设置的起始时间。
 * 直接调用 SQL 片段生成入口，不启动 Spring、不连接数据库。
 */
public class Regression {
    private static int scenarios;

    public static void main(String[] args) {
        oracleKeepsTimeOfDay();
        otherSourceStillTruncatesToDay();
        crossSourceUnchanged();
        oracleNonDateFieldUnchanged();
        System.out.println("PASS: " + scenarios + " date-range filter scenarios");
    }

    /** 单源 Oracle：两端都保留用户选择的时分秒。 */
    private static void oracleKeepsTimeOfDay() {
        String sql = extWhere("oracle", "date", false, "2026-11-24 08:30:00", "2026-11-24 18:45:00");
        assertContains(sql, "'2026-11-24 08:30:00'", "oracle start keeps time of day");
        assertContains(sql, "'2026-11-24 18:45:00'", "oracle end keeps time of day");
        assertNotContains(sql, "'2026-11-24'", "oracle must not truncate the start to a bare date");
        scenarios++;
    }

    /** 其他数据源（date 语义为纯日期）：保持原有按天补齐行为。 */
    private static void otherSourceStillTruncatesToDay() {
        String sql = extWhere("mysql", "date", false, "2026-11-24 08:30:00", "2026-11-24 18:45:00");
        assertContains(sql, "'2026-11-24' AND '2026-11-24 23:59:59'", "mysql keeps whole-day range");
        scenarios++;
    }

    /** 跨源（Calcite）走时间戳分支，不受本次改动影响。 */
    private static void crossSourceUnchanged() {
        String sql = extWhere("oracle", "date", true, "2026-11-24 08:30:00", "2026-11-24 18:45:00");
        assertContains(sql, "UNIX_TIMESTAMP", "cross-source keeps the timestamp branch");
        assertNotContains(sql, "2026-11-24 08:30:00", "cross-source does not emit formatted literals");
        scenarios++;
    }

    /** Oracle 的非 date 字段（例如 timestamp 列）本就使用全格式，改动后行为不变。 */
    private static void oracleNonDateFieldUnchanged() {
        String sql = extWhere("oracle", "timestamp", false, "2026-11-24 08:30:00", "2026-11-24 18:45:00");
        assertContains(sql, "'2026-11-24 08:30:00'", "oracle timestamp start keeps time of day");
        assertContains(sql, "'2026-11-24 18:45:00'", "oracle timestamp end keeps time of day");
        scenarios++;
    }

    private static String extWhere(String dsType, String fieldType, boolean isCross, String start, String end) {
        SQLMeta meta = new SQLMeta();
        meta.setTable(SQLObj.builder().tableName("t_a_0").tableAlias("t_a_0").build());

        DatasetTableFieldDTO field = new DatasetTableFieldDTO();
        field.setId(1L);
        field.setDataeaseName("f_15fd03b3c6f81665");
        field.setOriginName("f_15fd03b3c6f81665");
        field.setType(fieldType);
        field.setDeType(1);
        field.setDeExtractType(1);

        ChartExtFilterDTO filter = new ChartExtFilterDTO();
        filter.setComponentId(1L);
        filter.setFieldId("1");
        filter.setOperator("between");
        filter.setValue(List.of(millis(start), millis(end)));
        filter.setDatasetTableField(field);

        DatasourceSchemaDTO schema = new DatasourceSchemaDTO();
        schema.setType(dsType);
        Map<Long, DatasourceSchemaDTO> dsMap = new HashMap<>();
        dsMap.put(1L, schema);

        List<ChartExtFilterDTO> filters = new ArrayList<>();
        filters.add(filter);
        ExtWhere2Str.extWhere2sqlOjb(meta, filters, List.of(field), isCross, dsMap, null, null, null);
        String sql = meta.getExtWheres();
        if (sql == null) throw new AssertionError("no ext where generated for " + dsType + "/" + fieldType);
        return sql;
    }

    private static String millis(String localDateTime) {
        long epoch = LocalDateTime.parse(localDateTime.replace(' ', 'T'))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return String.valueOf(epoch);
    }

    private static void assertContains(String sql, String expected, String message) {
        if (!sql.contains(expected)) throw new AssertionError(message + " -> " + sql);
    }

    private static void assertNotContains(String sql, String unexpected, String message) {
        if (sql.contains(unexpected)) throw new AssertionError(message + " -> " + sql);
    }
}
