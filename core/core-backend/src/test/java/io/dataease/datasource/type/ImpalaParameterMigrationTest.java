package io.dataease.datasource.type;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class ImpalaParameterMigrationTest {

    @Test
    public void mapsLegacyAuthMechValuesZeroThroughFive() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("0", "auth=noSasl");
        expected.put("1", "auth=kerberos");
        expected.put("2", "auth=none");
        expected.put("3", "auth=ldap");
        expected.put("4", "auth=ldap;ssl=true");
        expected.put("5", "auth=noSasl;ssl=true");

        expected.forEach((mode, hiveParams) -> {
            Impala impala = newHost("AuthMech=" + mode);
            assertEquals("AuthMech=" + mode, hostUrl(hiveParams), impala.getJdbc());
        });
    }

    @Test
    public void removesUnsupportedAuthMechButKeepsOtherParams() {
        Impala impala = newHost("AuthMech=6;TransportMode=http;HTTPPath=cliservice");

        assertEquals(hostUrl("TransportMode=http;HTTPPath=cliservice"), impala.getJdbc());
    }

    @Test
    public void keepsExplicitHiveAuthAndSslParams() {
        Impala impala = newHost("AuthMech=4;auth=noSasl;ssl=false");

        assertEquals(hostUrl("auth=noSasl;ssl=false"), impala.getJdbc());
    }

    @Test
    public void migratesLegacyJdbcUrlAndCredentials() {
        Impala impala = newUrl("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret");

        assertEquals("jdbc:hive2://127.0.0.1:21050/default;auth=ldap", impala.getJdbc());
        assertEquals("fixture", impala.getUsername());
        assertEquals("secret", impala.getPassword());
    }

    @Test
    public void normalizesLegacyParamsInHiveJdbcUrl() {
        Impala impala = newUrl("jdbc:hive2://127.0.0.1:21050/default;AuthMech=0;TransportMode=http");

        assertEquals("jdbc:hive2://127.0.0.1:21050/default;TransportMode=http;auth=noSasl", impala.getJdbc());
    }

    @Test
    public void leavesExplicitClouderaDriverParamsUntouched() {
        Impala impala = newUrl("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret");
        impala.setDriver("com.cloudera.impala.jdbc.Driver");
        impala.setCustomDriver("uploaded");

        assertEquals("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret", impala.getJdbc());
    }

    private Impala newHost(String extraParams) {
        Impala impala = new Impala();
        impala.setUrlType("hostName");
        impala.setHost("127.0.0.1");
        impala.setPort(21050);
        impala.setDataBase("default");
        impala.setExtraParams(extraParams);
        return impala;
    }

    private Impala newUrl(String jdbcUrl) {
        Impala impala = new Impala();
        impala.setUrlType("jdbcUrl");
        impala.setJdbcUrl(jdbcUrl);
        return impala;
    }

    private String hostUrl(String params) {
        return "jdbc:hive2://127.0.0.1:21050/default;" + params;
    }
}
