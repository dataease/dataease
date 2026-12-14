import io.dataease.datasource.type.Mysql;
import io.dataease.utils.JsonUtil;

/**
 * Reproduces the read-side failure that follows a stored configuration carrying a
 * parameter the JDBC security policy rejects, without starting the application or
 * touching a database.
 *
 * The datasource read endpoints deserialize the stored configuration into a typed
 * bean and serialize it back to build the form representation. That serialization
 * calls Mysql#getJdbc(), which runs JdbcUrlSecurityPolicy#validate. Configurations
 * saved before the policy rejected a parameter (for example allowLoadLocalInfile=true)
 * therefore fail to serialize. JsonUtil#toJSONString swallows the failure and returns
 * null, and the callers used to call toString() on it, so the whole read request
 * turned into an HTTP 500 "操作失败，请联系管理员。".
 */
public class Regression {
    private static int checks;

    private static final String STORED = """
            {"type":"mysql","urlType":"jdbcUrl","host":"127.0.0.1","port":3306,"dataBase":"demo",            "username":"u","password":"p","driver":"org.mariadb.jdbc.Driver",            "extraParams":"characterEncoding=UTF-8&useSSL=false",            "jdbcUrl":"jdbc:mysql://127.0.0.1:3306/demo?allowLoadLocalInfile=true"}""";

    public static void main(String[] args) {
        // The stored configuration still fails to serialize: that is the situation the callers must survive.
        Mysql rejected = JsonUtil.parseObject(STORED, Mysql.class);
        check(rejected != null, "stored configuration still deserializes into the typed bean");
        check(JsonUtil.toJSONString(rejected) == null,
                "serializing a configuration with a rejected parameter still fails");

        // The fallback keeps the response one JSON document instead of a NullPointerException.
        String fallback = JsonUtil.toJSONStringOrDefault(rejected, STORED);
        check(STORED.equals(fallback), "the form representation falls back to the stored configuration");

        // A configuration the policy accepts must go through serialization unchanged, not take the fallback.
        String accepted = STORED.replace("allowLoadLocalInfile=true", "allowLoadLocalInfile=false");
        Mysql ok = JsonUtil.parseObject(accepted, Mysql.class);
        String serialized = JsonUtil.toJSONStringOrDefault(ok, accepted);
        check(!accepted.equals(serialized), "an accepted configuration is still reformatted");
        check(serialized.contains("\"jdbc\""), "the reformatted document keeps the computed jdbc property");

        System.out.println("PASS: " + checks + " checks");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
