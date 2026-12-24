package io.dataease.engine.utils;

import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.FieldGroupDTO;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * CWE-89 回归：分组字段（extField=3）的数值/时间边界必须是字面量，
 * 拒绝通过 CASE 表达式边界值注入 SQL。
 */
public class GroupFieldBoundInjectionTest {

    private DatasourceSchemaDTO schema() {
        DatasourceSchemaDTO schema = new DatasourceSchemaDTO();
        schema.setType("mysql");
        return schema;
    }

    private DatasetTableFieldDTO originField(int deType) {
        DatasetTableFieldDTO field = new DatasetTableFieldDTO();
        field.setId(100L);
        field.setDataeaseName("amount");
        field.setDeType(deType);
        return field;
    }

    private DatasetTableFieldDTO numericGroupField(String min, String max) {
        DatasetTableFieldDTO dto = new DatasetTableFieldDTO();
        dto.setId(200L);
        dto.setOriginName("100");
        dto.setOtherGroup("其他");
        FieldGroupDTO group = new FieldGroupDTO();
        group.setName("g1");
        group.setMin(min);
        group.setMax(max);
        group.setMinTerm("ge");
        group.setMaxTerm("le");
        dto.setGroupList(List.of(group));
        return dto;
    }

    private DatasetTableFieldDTO dateGroupField(String startTime, String endTime) {
        DatasetTableFieldDTO dto = new DatasetTableFieldDTO();
        dto.setId(201L);
        dto.setOriginName("100");
        dto.setOtherGroup("其他");
        FieldGroupDTO group = new FieldGroupDTO();
        group.setName("g1");
        group.setStartTime(startTime);
        group.setEndTime(endTime);
        dto.setGroupList(List.of(group));
        return dto;
    }

    @Test
    public void rejectsSqlInjectionInNumericGroupBound() {
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                numericGroupField("0 THEN version() WHEN 0", "1000000"),
                List.of(originField(2)), false, Map.of(1L, schema()), null));
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                numericGroupField("0", "1000000 THEN version() WHEN 0"),
                List.of(originField(3)), false, Map.of(1L, schema()), null));
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                numericGroupField("0", "1);select 1--"),
                List.of(originField(4)), false, Map.of(1L, schema()), null));
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                numericGroupField("", "1"),
                List.of(originField(2)), false, Map.of(1L, schema()), null));
    }

    @Test
    public void rejectsNonLiteralBoundsForAllNumericTypes() {
        String[] invalid = {null, "", " ", "0+/*!50000SLEEP*/(2)",
                "(SELECT 1)", "0+1", "NaN", "Infinity", "0 -- comment", "0\n"};
        for (int deType : new int[]{2, 3, 4}) {
            for (boolean cross : new boolean[]{false, true}) {
                for (String value : invalid) {
                    assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                            numericGroupField(value, "99"),
                            List.of(originField(deType)), cross, Map.of(1L, schema()), null));
                    assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                            numericGroupField("0", value),
                            List.of(originField(deType)), cross, Map.of(1L, schema()), null));
                }
                String sql = Utils.transGroupFieldToSql(
                        numericGroupField("-1.25e-2", "2E+3"),
                        List.of(originField(deType)), cross, Map.of(1L, schema()), null);
                assertTrue(sql, sql.contains("> -1.25e-2"));
                assertTrue(sql, sql.contains("<= 2E+3"));
            }
        }
    }

    @Test
    public void rejectsSqlInjectionInDateGroupBound() {
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                dateGroupField("2024-01-01 00:00:00' OR '1'='1", "2024-12-31 23:59:59"),
                List.of(originField(1)), false, Map.of(1L, schema()), null));
        assertThrows(DEException.class, () -> Utils.transGroupFieldToSql(
                dateGroupField("2024-01-01 00:00:00", "2024-12-31 23:59:59';select 1--"),
                List.of(originField(1)), false, Map.of(1L, schema()), null));
    }

    @Test
    public void allowsValidGroupBounds() {
        String sql = Utils.transGroupFieldToSql(
                numericGroupField("0", "1000000"),
                List.of(originField(2)), false, Map.of(1L, schema()), null);
        assertTrue(sql, sql.contains("> 0"));
        assertTrue(sql, sql.contains("<= 1000000"));

        String dateSql = Utils.transGroupFieldToSql(
                dateGroupField("2024-01-01 00:00:00", "2024-12-31 23:59:59"),
                List.of(originField(1)), false, Map.of(1L, schema()), null);
        assertTrue(dateSql, dateSql.contains("'2024-01-01 00:00:00'"));
        assertTrue(dateSql, dateSql.contains("'2024-12-31 23:59:59'"));
    }
}
