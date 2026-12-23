package io.dataease.datasource.manage;

import io.dataease.datasource.provider.H2EngineProvider;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

/**
 * 多表批量换表失败补偿回归夹具。
 * 直接调用 DatasourceSyncManage.switchTablesInTransaction，用 H2 内存库验证：
 * 1) A 成功、B 失败时，A 旧数据必须可恢复（旧表不被提前 DROP）；
 * 2) 修复后重试能成功提交，且切换后延迟清理 tmp 旧表；
 * 3) A 自身中途失败时，已执行的步骤可以逆序补偿回原状态。
 */
public class SwitchTablesCompensationRegression {

    public static void main(String[] args) throws Exception {
        Class.forName("org.h2.Driver");
        aSucceedsBFails();
        aFailsMidSwitch();
        System.out.println("PASS: switch tables compensation and deferred cleanup");
    }

    private static void aSucceedsBFails() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:switch_a_b;DB_CLOSE_DELAY=-1", "sa", "")) {
            createTable(conn, "A", 100);
            createTable(conn, "tmp_A", 200);
            createTable(conn, "B", 10);
            createTable(conn, "tmp_B", 20);
            // 故障注入：同名备份表让 B 的首次改名失败（42S01）。
            createTable(conn, "B_tmp", 99);

            expectFailure(conn, "B switch must fail while B_tmp exists");

            // A 已执行的三步改名必须被逆序补偿回原状态，且旧数据未被提前删除。
            assertTable(conn, "A", 100);
            assertTable(conn, "tmp_A", 200);
            assertTable(conn, "B", 10);
            assertTable(conn, "tmp_B", 20);
            assertTable(conn, "B_tmp", 99);
            assertMissing(conn, "A_tmp");

            // 清除故障后重试，应成功提交并延迟清理 tmp 旧表。
            dropTable(conn, "B_tmp");
            switchTables(conn);

            assertTable(conn, "A", 200);
            assertMissing(conn, "tmp_A");
            assertTable(conn, "B", 20);
            assertMissing(conn, "tmp_B");
            assertMissing(conn, "A_tmp");
            assertMissing(conn, "B_tmp");
        }
    }

    private static void aFailsMidSwitch() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:switch_a_fail;DB_CLOSE_DELAY=-1", "sa", "")) {
            createTable(conn, "A", 100);
            // 故意不建 tmp_A：A 的第二步 tmp_A -> A 会失败，验证 A 第一步已执行后的逆序补偿。
            createTable(conn, "B", 10);
            createTable(conn, "tmp_B", 20);

            expectFailure(conn, "A switch must fail while tmp_A is missing");

            assertTable(conn, "A", 100);
            assertMissing(conn, "tmp_A");
            assertMissing(conn, "A_tmp");
            assertTable(conn, "B", 10);
            assertTable(conn, "tmp_B", 20);

            // 补建 tmp_A 后重试，应成功提交。
            createTable(conn, "tmp_A", 200);
            switchTables(conn);

            assertTable(conn, "A", 200);
            assertMissing(conn, "tmp_A");
            assertTable(conn, "B", 20);
            assertMissing(conn, "tmp_B");
        }
    }

    private static void switchTables(Connection conn) throws Exception {
        DatasourceSyncManage.switchTablesInTransaction(conn, new H2EngineProvider(),
                List.of("A", "B"), List.of(), null);
    }

    private static void expectFailure(Connection conn, String message) {
        try {
            switchTables(conn);
            throw new AssertionError(message);
        } catch (AssertionError e) {
            throw e;
        } catch (Exception expected) {
            // 预期失败。
        }
    }

    private static void createTable(Connection conn, String name, int value) throws Exception {
        dropTable(conn, name);
        try (Statement statement = conn.createStatement()) {
            statement.execute("CREATE TABLE \"" + name + "\" (\"v\" INT)");
            statement.execute("INSERT INTO \"" + name + "\" VALUES (" + value + ")");
        }
    }

    private static void dropTable(Connection conn, String name) throws Exception {
        try (Statement statement = conn.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS \"" + name + "\"");
        }
    }

    private static void assertTable(Connection conn, String name, int expected) throws Exception {
        try (Statement statement = conn.createStatement();
             ResultSet result = statement.executeQuery("SELECT \"v\" FROM \"" + name + "\"")) {
            if (!result.next()) {
                throw new AssertionError(name + " should contain one row");
            }
            int actual = result.getInt(1);
            if (actual != expected) {
                throw new AssertionError(name + ": expected " + expected + ", got " + actual);
            }
        }
    }

    private static void assertMissing(Connection conn, String name) throws Exception {
        try (Statement statement = conn.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM \"" + name + "\"")) {
            throw new AssertionError(name + " should not exist");
        } catch (org.h2.jdbc.JdbcSQLSyntaxErrorException missing) {
            // 预期表不存在。
        }
    }
}
