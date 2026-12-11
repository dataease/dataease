package io.dataease.datasource.manage;

import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.auto.repository.CoreDeEngineRepository;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.datasource.type.H2;
import io.dataease.datasource.type.StarRocks;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.result.ResultMessage;
import io.dataease.template.dao.auto.entity.DeTemplateVersion;
import io.dataease.template.dao.auto.mapper.DeTemplateVersionRepository;
import io.dataease.utils.*;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.Example;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Transactional(rollbackFor = Exception.class)
public class EngineManage {
    @Resource
    private Environment env;
    @Resource
    private CoreDeEngineRepository coreDeEngineRepository;
    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Resource
    private EngineConfigManage engineConfigManage;
    @Resource
    private CalciteProvider calciteProvider;
    @Resource
    private CommonThreadPool commonThreadPool;
    private final Set<String> pendingPoolRefresh = java.util.concurrent.ConcurrentHashMap.newKeySet();
    @Resource
    private DataSourceManage dataSourceManage;
    @Resource
    private ResourceMoveGuard resourceMoveGuard;
    @Value("${dataease.path.engine:jdbc:h2:/opt/dataease3.0/desktop_data;AUTO_SERVER=TRUE;AUTO_RECONNECT=TRUE;MODE=MySQL;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DATABASE_TO_UPPER=FALSE}")
    private String engineUrl;

    @Resource
    private DeTemplateVersionRepository deTemplateVersionRepository;


    public CoreDeEngine info() throws DEException {
        return engineConfigManage.info();
    }

    public CoreDatasource getDeEngine() {
        return engineConfigManage.getDeEngine();
    }


    public CoreDatasource deEngine() {
        return engineConfigManage.deEngine();
    }

    public void validate(CoreDeEngine engine, boolean updateStatus) throws Exception {
        if (StringUtils.isEmpty(engine.getType()) || StringUtils.isEmpty(engine.getConfiguration())) {
            throw new Exception("未完整设置数据引擎");
        }
        validateH2JdbcConfig(engine);
        String status = "";
        try {
            if (StringUtils.equalsIgnoreCase(engine.getType(), "StarRocks")) {
                StarRocks starRocks = JsonUtil.parseObject(engine.getConfiguration(), StarRocks.class);
                if (starRocks != null) {
                    if (starRocks.getFePort() == null || starRocks.getFePort() < 1 || starRocks.getFePort() > 65535) {
                        DEException.throwException("FE HTTP端口范围为1-65535");
                    }
                    if (starRocks.getBePort() == null || starRocks.getBePort() < 1 || starRocks.getBePort() > 65535) {
                        DEException.throwException("BE HTTP端口范围为1-65535");
                    }
                }
            }
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            DatasourceDTO datasource = new DatasourceDTO();
            BeanUtils.copyBean(datasource, engine);
            datasourceRequest.setDatasource(datasource);
            Provider provider = ProviderFactory.getProvider(engine.getType());
            provider.checkStatus(datasourceRequest);
            status = "success";
            schedulePoolRefresh(engine, datasource);
        } catch (Exception e) {
            status = "Error";
            DEException.throwException("校验失败：" + e.getMessage());
        } finally {
            if (updateStatus) {
                engine = coreDeEngineRepository.findById(engine.getId()).orElse(null);
                if (engine != null) {
                    engine.setStatus(status);
                    coreDeEngineRepository.saveAndFlush(engine);
                }
            }
        }
    }

    private void schedulePoolRefresh(CoreDeEngine engine, DatasourceDTO datasource) {
        if (!(ProviderFactory.getProvider(engine.getType()) instanceof CalciteProvider calciteProvider)) {
            return;
        }
        String key = engine.getId() == null ? "engine-" + System.identityHashCode(engine) : String.valueOf(engine.getId());
        if (!pendingPoolRefresh.add(key)) {
            return;
        }
        try {
            commonThreadPool.addTask(() -> {
                try {
                    calciteProvider.updateDsPoolAfterCheckStatus(datasource);
                } catch (Exception e) {
                    LogUtil.error("Failed to update ds pool after check status: " + e.getMessage(), e);
                } finally {
                    pendingPoolRefresh.remove(key);
                }
            });
        } catch (RuntimeException rejected) {
            pendingPoolRefresh.remove(key);
            LogUtil.error("Engine pool refresh rejected by shared queue: " + rejected.getMessage(), rejected);
        }
    }

    /**
     * H2 引擎只允许使用服务端生成的内置连接串，客户端不得通过 jdbc 或 jdbcUrl 自定义连接串。
     * 保存与校验共用此规则；冲突字段、单独提交、同时提交均 fail-closed 处理。
     */
    public void validateH2JdbcConfig(CoreDeEngine engine) {
        if (!StringUtils.equalsIgnoreCase(engine.getType(), "h2") || StringUtils.isBlank(engine.getConfiguration())) {
            return;
        }
        H2 h2 = JsonUtil.parseObject(engine.getConfiguration(), H2.class);
        if (h2 == null) {
            DEException.throwException("H2 engine does not support custom jdbcUrl");
        }
        String jdbc = StringUtils.trimToNull(h2.getJdbc());
        String jdbcUrl = StringUtils.trimToNull(h2.getJdbcUrl());
        if (StringUtils.isNotBlank(jdbc) && StringUtils.isNotBlank(jdbcUrl) && !StringUtils.equals(jdbc, jdbcUrl)) {
            DEException.throwException("H2 engine does not support custom jdbcUrl");
        }
        String effectiveJdbc = StringUtils.defaultIfBlank(jdbc, jdbcUrl);
        if (StringUtils.isBlank(effectiveJdbc)) {
            return;
        }
        // 保留既有危险连接参数校验，不绕过 JdbcUrlSecurityPolicy
        JdbcUrlSecurityPolicy.validate("h2", h2.getDriver(), effectiveJdbc, h2.getExtraParams());

        if (StringUtils.equals(effectiveJdbc, engineUrl)) {
            return;
        }
        if (engine.getId() != null) {
            CoreDeEngine stored = coreDeEngineRepository.findById(engine.getId()).orElse(null);
            if (stored != null && StringUtils.isNotBlank(stored.getConfiguration())) {
                H2 storedH2 = JsonUtil.parseObject(stored.getConfiguration(), H2.class);
                String storedEffective = storedH2 == null ? null : StringUtils.defaultIfBlank(storedH2.getJdbc(), storedH2.getJdbcUrl());
                if (StringUtils.equals(effectiveJdbc, storedEffective)) {
                    return;
                }
            }
        }
        DEException.throwException("H2 engine does not support custom jdbcUrl");
    }

    public ResultMessage save(CoreDeEngine engine) throws Exception {
        if (engine.getId() == null) {
            engine.setId(IDUtils.snowID());
            coreDeEngineRepository.saveAndFlush(engine);
        } else {
            coreDeEngineRepository.saveAndFlush(engine);
        }
        return ResultMessage.success(engine);
    }

    public void initSimpleEngine() throws Exception {
        initLocalDataSource();
        Specification<CoreDeEngine> spec = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (LocalModelUtils.isDesktop()) {
                predicates.add(criteriaBuilder.equal(root.get("type"), engineType.h2.name()));
            } else {
                predicates.add(criteriaBuilder.notEqual(root.get("type"), engineType.h2.name()));
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
        List<CoreDeEngine> deEngines = coreDeEngineRepository.findAll(spec);
        if (!CollectionUtils.isEmpty(deEngines)) {
            return;
        }
        CoreDeEngine engine = new CoreDeEngine();
        if (LocalModelUtils.isDesktop()) {
            engine.setType(engineType.h2.name());
            H2 h2 = new H2();
            h2.setJdbc(engineUrl);
            h2.setDataBase("PUBLIC");
            h2.setUsername(env.getProperty("spring.datasource.username"));
            h2.setPassword(env.getProperty("spring.datasource.password"));
            engine.setConfiguration(JsonUtil.toJSONString(h2).toString());
        } else {
            Map<String, String> configuration = parseJdbcUrl();
            if (configuration == null) return;
            engine.setType(configuration.get("type"));
            engine.setConfiguration((String) JsonUtil.toJSONString(configuration));
        }


        engine.setName("默认引擎");
        engine.setDescription("默认引擎");
        engine.setId(IDUtils.snowID());
        coreDeEngineRepository.saveAndFlush(engine);
    }


    public enum engineType {
        mysql("Mysql"),
        oracle("oracle"),
        h2("h2");
        private String alias;

        private engineType(String alias) {
            this.alias = alias;
        }

        public String getAlias() {
            return alias;
        }
    }

    public void initLocalDataSource() {
        CoreDatasource coreDatasource = new CoreDatasource();
        coreDatasource.setId(985188400292302848L);
        coreDatasource.setCreateTime(1715053684176L);
        Example<CoreDatasource> example = Example.of(coreDatasource);
        if (LocalModelUtils.isDesktop()) {
            if (coreDatasourceRepository.count(example) > 0) {
                return;
            }
            Map<String, String> configuration = new HashMap<>();
            configuration.put("jdbc", env.getProperty("spring.datasource.url"));
            configuration.put("dataBase", "PUBLIC");
            configuration.put("username", env.getProperty("spring.datasource.username"));
            configuration.put("password", env.getProperty("spring.datasource.password"));
            saveDemoDatasource(configuration, "h2");
            return;
        }

        // 版本检查
        Specification<DeTemplateVersion> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("version"), "985188400292302848"));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        // Spring Data JPA 在某些数据库下exists方法会自动生成 fetch first ? rows only，在 Oracle 11g 及以下会报 ORA-00933 错误
        // 使用count方法替代exists方法
        if (!(coreDatasourceRepository.count(example) > 0) && !(deTemplateVersionRepository.count(spec) > 0)) {
            Map<String, String> configuration = parseJdbcUrl();
            if (configuration == null) return;

            saveDemoDatasource(configuration, configuration.get("type"));

            DeTemplateVersion version = new DeTemplateVersion();
            version.setVersion("985188400292302848");
            version.setScript("Demo");
            version.setInstalledOn(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES));
            version.setSuccess(true);
            version.setInstalledRank(IDUtils.snowID());
            deTemplateVersionRepository.saveAndFlush(version);
        }
    }

    private void saveDemoDatasource(Map<String, String> configuration, String type) {
        DatasourceDTO initDatasource = new DatasourceDTO();
        initDatasource.setId(985188400292302848L);
        initDatasource.setName("Demo");
        initDatasource.setPid(0L);
        initDatasource.setType(type);
        initDatasource.setConfiguration((String) JsonUtil.toJSONString(configuration));
        initDatasource.setCreateTime(System.currentTimeMillis());
        initDatasource.setUpdateTime(System.currentTimeMillis());
        initDatasource.setCreateBy("1");
        initDatasource.setUpdateBy(1L);
        initDatasource.setStatus("success");
        initDatasource.setTaskStatus("WaitingForExecution");
        V3UserUtil.setUid(1L);
        resourceMoveGuard.lock();
        coreDatasourceRepository.findById(985188400292302848L).ifPresent(coreDatasource1 -> {
            coreDatasourceRepository.deleteById(coreDatasource1.getId());
            boolean notFullDs = List.of("folder", "Excel", "API").stream().allMatch(e -> !StringUtils.contains(coreDatasource1.getType(), e));
            if (notFullDs) {
                calciteProvider.delete(coreDatasource1);
            }
        });
        dataSourceManage.innerSave(initDatasource);
    }

    /**
     * 定义一个接口，用于解析不同数据库类型的JDBC URL
     * 该接口包含一个parse方法，接受JDBC URL和Spring Environment对象
     * 返回一个Map<String, String>，包含解析后的连接配置
     */
    public interface JdbcUrlParser {
        Map<String, String> parse(String url, Environment env);
    }

    /**
     * MySQL JDBC URL解析器实现
     */
    public static class MysqlJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:mysql://(.*):(\\d+)/(.*)\\?(.*)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            config.put("host", matcher.group(1));
            config.put("port", matcher.group(2));
            config.put("dataBase", matcher.group(3));
            if (matcher.groupCount() == 4) {
                config.put("extraParams", matcher.group(4));
            }
            config.put("type", "mysql");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            return config;
        }
    }

    public static class MariadbJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:mariadb://(.*):(\\d+)/(.*)\\?(.*)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            config.put("host", matcher.group(1));
            config.put("port", matcher.group(2));
            config.put("dataBase", matcher.group(3));
            if (matcher.groupCount() == 4) {
                config.put("extraParams", matcher.group(4));
            }
            config.put("type", "mysql");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            return config;
        }
    }


    public static class PgJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:(?:postgresql|kingbase8|kingbase|gaussdb)://(.*):(\\d+)/(.*?)(?:\\?(.*))?$");
        private static final Pattern SCHEMA_PATTERN = Pattern.compile("(^|&)currentSchema=([^&]+)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            config.put("host", matcher.group(1));
            config.put("port", matcher.group(2));
            config.put("dataBase", matcher.group(3));
            String params = matcher.group(4);
            if (StringUtils.isNotEmpty(params)) {
                Matcher schema = SCHEMA_PATTERN.matcher(params);
                if (schema.find()) {
                    String schemaValue = schema.group(2);
                    if (StringUtils.isNotEmpty(schemaValue)) {
                        config.put("schema", schemaValue.replace("\"", ""));
                    }
                }
                config.put("extraParams", Arrays.stream(params.split("&"))
                    .filter(item -> !item.startsWith("currentSchema="))
                    .collect(java.util.stream.Collectors.joining("&")));
            } else {
                config.put("extraParams", "");
            }
            String driverClassName = env.getProperty("spring.datasource.driver-class-name");
            String type = "pg";
            if (url.startsWith("jdbc:kingbase")) {
                type = "kingbase";
                driverClassName = StringUtils.defaultIfBlank(driverClassName, "com.kingbase8.Driver");
            } else if (url.startsWith("jdbc:gaussdb")) {
                type = "gaussdb";
                driverClassName = StringUtils.defaultIfBlank(driverClassName, "com.huawei.gaussdb.jdbc.Driver");
            }
            if (StringUtils.isNotEmpty(driverClassName)) {
                config.put("driver", driverClassName);
            }
            config.put("type", type);
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            return config;
        }
    }

    public static class Gbase8cJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:gbase8c://(.*):(\\d+)/(.*?)(?:\\?(.*))?$");
        private static final Pattern SCHEMA_PATTERN = Pattern.compile("(^|&)currentSchema=([^&]+)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            String host = matcher.group(1);
            String port = matcher.group(2);
            String dataBase = matcher.group(3);
            config.put("host", host);
            config.put("port", port);
            config.put("dataBase", dataBase);
            String params = matcher.group(4);
            if (StringUtils.isNotEmpty(params)) {
                Matcher schema = SCHEMA_PATTERN.matcher(params);
                if (schema.find()) {
                    String schemaValue = schema.group(2);
                    if (StringUtils.isNotEmpty(schemaValue)) {
                        String decoded = URLDecoder.decode(schemaValue, StandardCharsets.UTF_8);
                        config.put("schema", StringUtils.unwrap(decoded, '"').replace("\"\"", "\""));
                    }
                }
                config.put("extraParams", Arrays.stream(params.split("&"))
                    .filter(item -> !item.startsWith("currentSchema="))
                    .collect(java.util.stream.Collectors.joining("&")));
            } else {
                config.put("extraParams", "");
            }
            config.putIfAbsent("schema", env.getProperty("spring.jpa.properties.hibernate.default_schema", "public"));
            // 运行时库是 GBase 8c，但 demo 数据源/默认引擎按 gaussdb 方式连接。
            config.put("type", "gaussdb");
            config.put("driver", "com.huawei.gaussdb.jdbc.Driver");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            return config;
        }
    }


    public static class SqlserverJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:sqlserver://(.*):(\\d+);(.*)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            config.put("host", matcher.group(1));
            config.put("port", matcher.group(2));
            if (matcher.groupCount() == 3) {
                String[] params = matcher.group(3).split(";");
                String extraParams = "";
                for (String s : params) {
                    if (s.startsWith("DatabaseName")) {
                        config.put("dataBase", s.split("=")[1]);
                    } else {
                        if (s.startsWith("currentSchema")) {
                            config.put("schema", s.split("=")[1]);
                        }
                        extraParams = extraParams + s + ";";
                    }
                }
                config.put("extraParams", extraParams);
            }
            if (StringUtils.isNotEmpty(env.getProperty("spring.datasource.hikari.schema"))) {
                config.put("schema", env.getProperty("spring.datasource.hikari.schema"));
            }
            if (StringUtils.isNotEmpty(env.getProperty("spring.jpa.properties.hibernate.default_schema"))) {
                config.put("schema", env.getProperty("spring.jpa.properties.hibernate.default_schema"));
            }
            config.put("type", "sqlServer");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            return config;
        }
    }

    public static class DmJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN = Pattern.compile("jdbc:dm://(.*):(\\d+)(?:\\?(.*))?$");
        private static final Pattern SCHEMA_PATTERN = Pattern.compile("(^|&)schema=([^&]+)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher matcher = PATTERN.matcher(url);
            if (!matcher.find()) return null;
            Map<String, String> config = new HashMap<>();
            config.put("host", matcher.group(1));
            config.put("port", matcher.group(2));
            String params = matcher.group(3);
            if (StringUtils.isNotEmpty(params)) {
                Matcher schemaMatcher = SCHEMA_PATTERN.matcher(params);
                if (schemaMatcher.find()) {
                    config.put("schema", schemaMatcher.group(2));
                }
                config.put("extraParams", Arrays.stream(params.split("&"))
                    .filter(item -> !item.startsWith("schema="))
                    .collect(java.util.stream.Collectors.joining("&")));
            } else {
                config.put("extraParams", "");
            }
            if (StringUtils.isEmpty(config.get("schema"))) {
                config.put("schema", env.getProperty("spring.jpa.properties.hibernate.default_schema"));
            }
            config.put("type", "dm");
            config.put("dataBase", "");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            config.put("initialPoolSize", "50");
            config.put("minPoolSize", "50");
            config.put("maxPoolSize", "100");
            config.put("queryTimeout", "30");
            return config;
        }
    }

    /**
     * Oracle JDBC URL解析器实现
     * 支持两种格式的Oracle JDBC URL：
     * 1. jdbc:oracle:thin:@host:port:serviceName
     * 2. jdbc:oracle:thin:@//host:port/serviceName
     */
    public static class OracleJdbcUrlParser implements JdbcUrlParser {
        private static final Pattern PATTERN1 = Pattern.compile("jdbc:oracle:thin:@(.*):(\\d+)/(.*)\\?(.*)");
        private static final Pattern PATTERN2 = Pattern.compile("jdbc:oracle:thin:@(.*):(\\d+):(.*)\\?(.*)");

        @Override
        public Map<String, String> parse(String url, Environment env) {
            Matcher m1 = PATTERN1.matcher(url);
            Matcher m2 = PATTERN2.matcher(url);
            Map<String, String> config = new HashMap<>();
            if (m1.find()) {
                config.put("host", m1.group(1));
                config.put("port", m1.group(2));
                config.put("dataBase", m1.group(3));
                if (m1.groupCount() == 4) {
                    config.put("extraParams", m1.group(4));
                }
                config.put("connectionType", "serviceName");
            } else if (m2.find()) {
                config.put("host", m2.group(1));
                config.put("port", m2.group(2));
                config.put("dataBase", m2.group(3));
                if (m2.groupCount() == 4) {
                    config.put("extraParams", m2.group(4));
                }
                config.put("connectionType", "sid");
            } else {
                return null;
            }
            config.put("type", "oracle");
            config.put("username", env.getProperty("spring.datasource.username"));
            config.put("password", env.getProperty("spring.datasource.password"));
            config.put("schema", getCurrentSchema(env.getProperty("spring.datasource.hikari.connection-init-sql")));
            return config;
        }

        /**
         * 提取 Oracle ev 中的spring.datasource.hikari.connection-init-sql
         * 格式为：-Dspring.datasource.hikari.connection-init-sql="ALTER SESSION SET CURRENT_SCHEMA = JIANNENG1"
         *
         * @param arg
         * @return
         */
        public static String getCurrentSchema(String arg) {
            // 匹配等号后最后一个非空白字符串
            Pattern pattern = Pattern.compile("CURRENT_SCHEMA\\s*=\\s*([\\w\\d_#]+)", Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(arg);
            if (matcher.find()) {
                return matcher.group(1).toUpperCase();
            }
            // 如果没有匹配到，返回默认值
            return "USERS";
        }
    }

    /**
     * JDBC URL解析器映射
     */
    private static volatile Map<String, JdbcUrlParser> parserMap;

    /**
     * 按需注册JDBC URL解析器
     *
     * @param env Spring Environment
     * @return 包含不同数据库类型的JDBC URL解析器的Map
     */
    private Map<String, JdbcUrlParser> getParserMap(Environment env) {
        if (parserMap == null) {
            synchronized (EngineManage.class) {
                if (parserMap == null) {
                    parserMap = new HashMap<>();
                    String jdbcUrl = env.getProperty("spring.datasource.url");
                    if (jdbcUrl != null) {
                        if (jdbcUrl.startsWith("jdbc:mysql://")) {
                            parserMap.put("jdbc:mysql://", new MysqlJdbcUrlParser());
                        }
                        if (jdbcUrl.startsWith("jdbc:mariadb://")) {
                            parserMap.put("jdbc:mariadb://", new MariadbJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:oracle:thin:@")) {
                            parserMap.put("jdbc:oracle:thin:@", new OracleJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:postgresql://")) {
                            parserMap.put("jdbc:postgresql://", new PgJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:kingbase8://")) {
                            parserMap.put("jdbc:kingbase8://", new PgJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:kingbase://")) {
                            parserMap.put("jdbc:kingbase://", new PgJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:gaussdb://")) {
                            parserMap.put("jdbc:gaussdb://", new PgJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:gbase8c://")) {
                            parserMap.put("jdbc:gbase8c://", new Gbase8cJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:sqlserver://")) {
                            parserMap.put("jdbc:sqlserver://", new SqlserverJdbcUrlParser());
                        } else if (jdbcUrl.startsWith("jdbc:dm://")) {
                            parserMap.put("jdbc:dm://", new DmJdbcUrlParser());
                        }
                    }
                }
            }
        }
        return parserMap;
    }

    /**
     * 解析JDBC URL
     *
     * @return 解析后的连接配置Map，包含host, port, dataBase, extraParams, type, username, password等信息
     */
    private Map<String, String> parseJdbcUrl() {
        String url = env.getProperty("spring.datasource.url");
        if (StringUtils.isEmpty(url)) {
            return null;
        }
        Map<String, JdbcUrlParser> map = getParserMap(env);
        return map.entrySet().stream()
            .filter(e -> url.startsWith(e.getKey()))
            .map(e -> e.getValue().parse(url, env))
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

}
