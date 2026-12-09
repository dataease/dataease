package io.dataease.datasource.manage;

import io.dataease.datasource.provider.H2EngineProvider;
import io.dataease.extensions.datasource.dto.TableField;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Excel 追加 1,000 行分批写入的事务回归夹具。
 * 直接调用 DatasourceSyncManage.writeRowsInTransaction，用 H2 内存库验证：
 * 1) 第二批失败时第一批也必须回滚；
 * 2) 修正后重试不会产生重复数据。
 */
public class ExcelAppendTransactionRegression {

    private static final String TABLE = "EXCEL_APPEND_TX";
    private static final int BATCH_SIZE = 1000;

    public static void main(String[] args) throws Exception {
        String url = System.getProperty("append.tx.jdbc.url",
                "jdbc:h2:mem:append_tx;MODE=MySQL;DB_CLOSE_DELAY=-1");
        Class.forName("org.h2.Driver");
        try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
            createTable(conn);
            List<TableField> fields = fields();
            H2EngineProvider engineProvider = new H2EngineProvider();

            // 第一批 1,000 行正常，第二批包含重复主键，整表必须回滚。
            List<String[]> failingRows = rows(1500);
            failingRows.set(BATCH_SIZE, new String[]{"1", "duplicate-in-second-batch"});
            conn.setAutoCommit(false);
            try {
                DatasourceSyncManage.writeRowsInTransaction(conn, engineProvider, TABLE,
                        fields, failingRows, null, 5);
                conn.commit();
                throw new AssertionError("Second batch should fail on duplicate primary key");
            } catch (Exception expected) {
                conn.rollback();
            }
            assertEquals(0L, count(conn), "First 1,000 rows must be rolled back");

            // 修正后重试 1,500 行，只能成功写入一次。
            List<String[]> validRows = rows(1500);
            conn.setAutoCommit(false);
            DatasourceSyncManage.writeRowsInTransaction(conn, engineProvider, TABLE,
                    fields, validRows, null, 5);
            conn.commit();
            assertEquals(1500L, count(conn), "Retry must write exactly 1,500 rows without duplicates");

            System.out.println("PASS: excel append transaction rollback and retry");
        }
    }

    private static List<String[]> rows(int total) {
        List<String[]> rows = new ArrayList<>(total);
        for (int i = 1; i <= total; i++) {
            rows.add(new String[]{String.valueOf(i), "row-" + i});
        }
        return rows;
    }

    private static List<TableField> fields() {
        TableField id = new TableField();
        id.setName("id");
        id.setFieldType("LONG");
        id.setChecked(true);
        id.setPrimaryKey(true);

        TableField name = new TableField();
        name.setName("name");
        name.setFieldType("TEXT");
        name.setChecked(true);

        return List.of(id, name);
    }

    private static void createTable(Connection conn) throws Exception {
        try (Statement statement = conn.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS \"" + TABLE + "\"");
            statement.execute("CREATE TABLE \"" + TABLE + "\" ("
                    + "\"id\" BIGINT PRIMARY KEY, \"name\" VARCHAR(255))");
        }
    }

    private static long count(Connection conn) throws Exception {
        try (Statement statement = conn.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM \"" + TABLE + "\"")) {
            result.next();
            return result.getLong(1);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected " + expected + ", got " + actual);
        }
    }
}
