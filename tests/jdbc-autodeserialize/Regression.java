import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.datasource.type.Mysql;
import io.dataease.exception.DEException;
import io.dataease.utils.JsonUtil;

/**
 * Reproduces the datasource edit failure from #20272 without starting the
 * application or touching a database. The stored configuration carries
 * autoDeserialize=false; the edit endpoint serialises the Mysql bean to build
 * the form representation, that serialisation calls Mysql#getJdbc(), and the
 * JDBC policy used to reject the parameter outright. JsonUtil swallows the
 * serialisation failure and returns null, so the caller then fails with a
 * NullPointerException that surfaces as "操作失败，请联系管理员。".
 */
public class Regression {
    private static int checks;

    private static final String SAFE_URL =
            "jdbc:mysql://127.0.0.1:3306/demo?allowLoadLocalInfile=false&autoDeserialize=false";
    private static final String DANGEROUS_URL =
            "jdbc:mysql://127.0.0.1:3306/demo?allowLoadLocalInfile=false&autoDeserialize=true";

    public static void main(String[] args) {
        policy();
        serialization();
        System.out.println("PASS: " + checks + " checks");
    }

    /** The policy must follow allowLoadLocalInfile: only an explicit false passes. */
    private static void policy() {
        equal(SAFE_URL, JdbcUrlSecurityPolicy.validate("mysql", "org.mariadb.jdbc.Driver", SAFE_URL, null),
                "explicitly disabled autoDeserialize is accepted");
        equal("jdbc:mysql://127.0.0.1:3306/demo?AUTODESERIALIZE=FALSE",
                JdbcUrlSecurityPolicy.validate("mysql", "org.mariadb.jdbc.Driver",
                        "jdbc:mysql://127.0.0.1:3306/demo?AUTODESERIALIZE=FALSE", null),
                "parameter name and value are matched case-insensitively");
        equal("jdbc:mysql://127.0.0.1:3306/demo",
                JdbcUrlSecurityPolicy.validate("mysql", "org.mariadb.jdbc.Driver",
                        "jdbc:mysql://127.0.0.1:3306/demo", "autoDeserialize=false"),
                "the extraParams spelling is accepted too");
        equal("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=false",
                JdbcUrlSecurityPolicy.validate("mysql", "org.mariadb.jdbc.Driver",
                        "jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=false", ""),
                "an empty extraParams string is accepted alongside the url");
        rejected("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=true", null,
                "enabled autoDeserialize is still rejected");
        rejected("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize", null,
                "autoDeserialize without a value is rejected");
        rejected("jdbc:mysql://127.0.0.1:3306/demo", "autoDeserialize=true",
                "enabled autoDeserialize in extraParams is rejected");
        rejected("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=false&autoDeserialize=true", null,
                "a later duplicate that enables the parameter is rejected");
        rejected("jdbc:mysql://127.0.0.1:3306/demo", "autoDeserialize=false&autoDeserialize=true",
                "a later duplicate in extraParams that enables the parameter is rejected");
        rejected("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=FALSE%26autoDeserialize%3Dtrue", null,
                "an encoded duplicate is decoded before the decision");
        rejected("jdbc:mysql://127.0.0.1:3306/demo?autoDeserialize=0", null,
                "a non-boolean value is rejected");
    }

    /** Decoupled serialization reads historical configurations cleanly while getJdbc() still fails closed. */
    private static void serialization() {
        Mysql safeBean = parse(SAFE_URL);
        Object safe = JsonUtil.toJSONString(safeBean);
        check(safe != null, "serialising a configuration that disables autoDeserialize succeeds");
        check(safe != null && safe.toString().contains("\"jdbc\""),
                "the serialised form keeps the jdbc property so credential checks stay stable");
        check(safe != null && safe.toString().contains("autoDeserialize=false"),
                "the serialised form preserves the submitted parameter");
        check(safe != null && safe.toString().contains("\"urlType\":\"jdbcUrl\""),
                "the serialised form keeps urlType");
        equal(SAFE_URL + "&permitMysqlScheme=true", safeBean.getJdbc(),
                "building jdbc url accepts explicitly disabled autoDeserialize");

        Mysql dangerousBean = parse(DANGEROUS_URL);
        Object dangerousSerialized = JsonUtil.toJSONString(dangerousBean);
        check(dangerousSerialized != null,
                "serialising a stored configuration with autoDeserialize=true succeeds without invoking getJdbc()");
        check(dangerousSerialized != null && dangerousSerialized.toString().contains("autoDeserialize=true"),
                "serialising keeps the stored jdbcUrl for edit remediation");
        try {
            dangerousBean.getJdbc();
            throw new AssertionError("expected a rejection: getJdbc() with autoDeserialize=true must still fail closed");
        } catch (DEException expected) {
            checks++;
        }
    }

    private static Mysql parse(String jdbcUrl) {
        Object parsed = JsonUtil.parseObject(configuration(jdbcUrl), Mysql.class);
        if (parsed == null) {
            throw new AssertionError("could not parse the mysql configuration");
        }
        return (Mysql) parsed;
    }

    private static String configuration(String jdbcUrl) {
        return "{\"type\":\"mysql\",\"urlType\":\"jdbcUrl\",\"host\":\"127.0.0.1\",\"port\":3306,"
                + "\"dataBase\":\"demo\",\"username\":\"u\",\"password\":\"p\","
                + "\"driver\":\"org.mariadb.jdbc.Driver\","
                + "\"extraParams\":\"characterEncoding=UTF-8&useSSL=false\","
                + "\"jdbcUrl\":\"" + jdbcUrl + "\"}";
    }

    private static void rejected(String jdbcUrl, String extraParams, String description) {
        try {
            JdbcUrlSecurityPolicy.validate("mysql", "org.mariadb.jdbc.Driver", jdbcUrl, extraParams);
        } catch (DEException expected) {
            checks++;
            return;
        }
        throw new AssertionError("expected a rejection: " + description);
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
        checks++;
    }

    private static void equal(Object expected, Object actual, String description) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(description + ": expected <" + expected + "> but was <" + actual + ">");
        }
        checks++;
    }
}
