package io.dataease.datasource.type;

import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.provider.ExtendedJdbcClassLoader;
import io.dataease.utils.JsonUtil;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.jdbc.CalciteSchema;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.sql.dialect.ImpalaSqlDialect;
import org.apache.commons.dbcp2.BasicDataSource;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.net.URL;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLFeatureNotSupportedException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Logger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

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
            assertEquals("AuthMech=" + mode, hostUrl(hiveParams + ";socketTimeout=30000"), impala.getJdbc());
        });
    }

    @Test
    public void removesUnsupportedAuthMechButKeepsOtherParams() {
        Impala impala = newHost("AuthMech=6;TransportMode=http;HTTPPath=cliservice");

        assertEquals(hostUrl("transportMode=http;httpPath=cliservice;socketTimeout=30000"), impala.getJdbc());
    }

    @Test
    public void keepsExplicitHiveAuthAndSslParams() {
        Impala impala = newHost("AuthMech=4;auth=noSasl;ssl=false");

        assertEquals(hostUrl("auth=noSasl;ssl=false;socketTimeout=30000"), impala.getJdbc());
    }

    @Test
    public void migratesLegacyJdbcUrlAndCredentials() {
        Impala impala = newUrl("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret");

        assertEquals("jdbc:hive2://127.0.0.1:21050/default;auth=ldap;socketTimeout=30000", impala.getJdbc());
        assertEquals("fixture", impala.getUsername());
        assertEquals("secret", impala.getPassword());
    }

    @Test
    public void normalizesLegacyParamsInHiveJdbcUrl() {
        Impala impala = newUrl("jdbc:hive2://127.0.0.1:21050/default;AuthMech=0;TransportMode=http");

        assertEquals("jdbc:hive2://127.0.0.1:21050/default;transportMode=http;auth=noSasl;socketTimeout=30000", impala.getJdbc());
    }

    @Test
    public void leavesExplicitClouderaDriverParamsUntouched() {
        Impala impala = newUrl("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret;TransportMode=http;HTTPPath=cliservice");
        impala.setDriver("com.cloudera.impala.jdbc.Driver");
        impala.setCustomDriver("uploaded");

        assertEquals("jdbc:impala://127.0.0.1:21050/default;AuthMech=3;UID=fixture;PWD=secret;TransportMode=http;HTTPPath=cliservice", impala.getJdbc());
    }

    @Test
    public void normalizesLegacyTransportParamsWithoutAuthMech() {
        Impala impala = newHost("TransportMode=http;HTTPPath=cliservice");

        assertEquals(hostUrl("transportMode=http;httpPath=cliservice;socketTimeout=30000"), impala.getJdbc());
    }

    @Test
    public void cleansLegacyAuthMechDelimiterAndNormalizesHttpParams() {
        Impala impala = newHost("AuthMech=0;TransportMode=http;HTTPPath=cliservice");

        assertEquals(hostUrl("transportMode=http;httpPath=cliservice;auth=noSasl;socketTimeout=30000"), impala.getJdbc());
    }

    @Test
    public void migratesLegacyHttpJdbcUrl() {
        Impala impala = newUrl("jdbc:impala://127.0.0.1:32807/default;AuthMech=0;TransportMode=http;HTTPPath=cliservice");

        assertEquals("jdbc:hive2://127.0.0.1:32807/default;transportMode=http;httpPath=cliservice;auth=noSasl;socketTimeout=30000", impala.getJdbc());
    }

    @Test
    public void prefersExplicitCanonicalTransportParams() {
        Impala impala = newHost("TransportMode=http;transportMode=binary;HTTPPath=cliservice;httpPath=other");

        assertEquals(hostUrl("transportMode=binary;httpPath=other;socketTimeout=30000"), impala.getJdbc());
    }

    @Test
    public void usesConfiguredQueryTimeoutForSocketTimeout() {
        Impala impala = newHost("AuthMech=0");
        impala.setQueryTimeout(15);

        assertEquals(hostUrl("auth=noSasl;socketTimeout=15000"), impala.getJdbc());
    }

    @Test
    public void keepsExplicitSocketTimeout() {
        Impala impala = newHost("AuthMech=0;socketTimeout=5000");

        assertEquals(hostUrl("socketTimeout=5000;auth=noSasl"), impala.getJdbc());
    }

    @Test
    public void doesNotAddHiveSocketTimeoutForClouderaDriver() {
        Impala impala = newHost("AuthMech=0");
        impala.setDriver("com.cloudera.impala.jdbc.Driver");
        impala.setCustomDriver("uploaded");

        assertEquals("jdbc:impala://127.0.0.1:21050/default;AuthMech=0", impala.getJdbc());
    }

    @Test
    public void impalaSchemaCreationDoesNotConnectToDatabase() throws Exception {
        Impala configuration = newHost("AuthMech=0");
        configuration.setPort(1);
        DatasourceSchemaDTO ds = new DatasourceSchemaDTO();
        ds.setId(1L);
        ds.setType("impala");
        ds.setSchemaAlias("impala_schema_without_connect");
        ds.setConfiguration(String.valueOf(JsonUtil.toJSONString(configuration)));
        SchemaPlus rootSchema = CalciteSchema.createRootSchema(false, false).plus();
        BasicDataSource dataSource = new BasicDataSource();
        CalciteProvider provider = new CalciteProvider();
        ReflectionTestUtils.setField(provider, "extendedJdbcClassLoader", fakeDriverLoader());
        FakeHiveDriver.lastUrl = null;
        try {
            Method createSchema = CalciteProvider.class.getDeclaredMethod("createSchema",
                    DatasourceSchemaDTO.class, SchemaPlus.class, BasicDataSource.class);
            createSchema.setAccessible(true);
            JdbcSchema schema = (JdbcSchema) createSchema.invoke(provider, ds, rootSchema, dataSource);

            assertSame(ImpalaSqlDialect.DEFAULT, schema.dialect);
            assertNull("schema registration must not create a physical connection", FakeHiveDriver.lastUrl);
            assertEquals("jdbc:hive2://127.0.0.1:1/default;auth=noSasl;socketTimeout=30000", dataSource.getUrl());
        } finally {
            dataSource.close();
        }
    }

    @Test
    public void directConnectionUsesQueryTimeoutSocketTimeout() throws Exception {
        DatasourceDTO datasource = new DatasourceDTO();
        datasource.setId(1L);
        datasource.setType("impala");
        datasource.setConfiguration(String.valueOf(JsonUtil.toJSONString(newHost("AuthMech=0"))));
        CalciteProvider provider = new CalciteProvider();
        ReflectionTestUtils.setField(provider, "extendedJdbcClassLoader", fakeDriverLoader());
        FakeHiveDriver.lastUrl = null;

        provider.getConnection(datasource);

        assertEquals(hostUrl("auth=noSasl;socketTimeout=30000"), FakeHiveDriver.lastUrl);
    }

    private ExtendedJdbcClassLoader fakeDriverLoader() {
        return new ExtendedJdbcClassLoader(new URL[0], getClass().getClassLoader()) {
            @Override
            public Class<?> loadClass(String name) throws ClassNotFoundException {
                if ("org.apache.hive.jdbc.HiveDriver".equals(name)) {
                    return FakeHiveDriver.class;
                }
                return super.loadClass(name);
            }
        };
    }

    public static class FakeHiveDriver implements Driver {
        static String lastUrl;

        @Override
        public Connection connect(String url, Properties info) {
            lastUrl = url;
            return null;
        }

        @Override
        public boolean acceptsURL(String url) {
            return false;
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }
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
