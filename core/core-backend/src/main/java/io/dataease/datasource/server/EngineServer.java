package io.dataease.datasource.server;
import io.dataease.extensions.datasource.plugin.PooledDatasourceProvider;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.*;

import io.dataease.api.ds.EngineApi;
import io.dataease.exception.DEException;
import io.dataease.result.ResultCode;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDeEngineRepository;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.security.JdbcConfigurationSupport;
import io.dataease.datasource.type.*;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.Configuration;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;
import java.util.List;

@RestController
@RequestMapping("/engine")
@Transactional(rollbackFor = Exception.class)
public class EngineServer implements EngineApi {
    @Resource
    private CoreDeEngineRepository coreDeEngineRepository;
    @Resource
    private EngineManage engineManage;
    @Resource
    private CalciteProvider calciteProvider;
    @Resource
    private CommonThreadPool commonThreadPool;

    @Override
    public DatasourceDTO getEngine() {
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        List<CoreDeEngine> deEngines = coreDeEngineRepository.findAll();
        if (CollectionUtils.isEmpty(deEngines)) {
            return datasourceDTO;
        }
        BeanUtils.copyBean(datasourceDTO, deEngines.get(0));
        datasourceDTO.setConfiguration(configurationForEdit(datasourceDTO.getType(), datasourceDTO.getConfiguration()));
        return datasourceDTO;
    }

    @Override
    public void save(DatasourceDTO datasourceDTO) {
        String restored = StringUtils.isNotEmpty(datasourceDTO.getConfiguration())
                ? restoreConfiguration(datasourceDTO)
                : datasourceDTO.getConfiguration();
        CoreDeEngine coreDeEngine = new CoreDeEngine();
        BeanUtils.copyBean(coreDeEngine, datasourceDTO);
        coreDeEngine.setConfiguration(restored);
        engineManage.validateH2JdbcConfig(coreDeEngine);
        JdbcConfigurationSupport.validateJdbcConfiguration(coreDeEngine.getType(), coreDeEngine.getConfiguration());
        datasourceDTO.setConfiguration(restored);
        if (coreDeEngine.getId() == null) {
            coreDeEngine.setId(IDUtils.snowID());
            datasourceDTO.setId(coreDeEngine.getId());
            coreDeEngine.setCreateTime(System.currentTimeMillis());
            coreDeEngine.setUpdateTime(System.currentTimeMillis());
            coreDeEngineRepository.saveAndFlush(coreDeEngine);
        } else {
            coreDeEngine.setUpdateTime(System.currentTimeMillis());
            coreDeEngineRepository.saveAndFlush(coreDeEngine);
        }
        Long revision = coreDeEngine.getUpdateTime();
        commonThreadPool.addTask(() -> {
            CoreDeEngine ds = coreDeEngineRepository.findById(coreDeEngine.getId()).orElse(null);
            if (ds == null) {
                LogUtil.error("Failed to update engine status: engine not found, id=" + coreDeEngine.getId());
                return;
            }
            try {
                Provider provider = ProviderFactory.getProvider(datasourceDTO.getType());
                if (provider instanceof PooledDatasourceProvider pooled) {
                    pooled.rebuildPool(datasourceDTO);
                }else {
                    calciteProvider.update(datasourceDTO);
                }
                CoreDeEngine current = coreDeEngineRepository.findById(coreDeEngine.getId()).orElse(null);
                if (current != null && java.util.Objects.equals(current.getUpdateTime(), revision)) {
                    current.setStatus("success");
                    coreDeEngineRepository.saveAndFlush(current);
                } else {
                    LogUtil.info("Skip engine status update, a newer configuration revision exists for id=" + coreDeEngine.getId());
                }
            } catch (Exception e) {
                LogUtil.error("Failed to init engine: " + e.getMessage());
                CoreDeEngine current = coreDeEngineRepository.findById(coreDeEngine.getId()).orElse(null);
                if (current != null && java.util.Objects.equals(current.getUpdateTime(), revision)) {
                    current.setStatus("Error");
                    coreDeEngineRepository.saveAndFlush(current);
                } else {
                    LogUtil.info("Skip engine error status update, a newer configuration revision exists for id=" + coreDeEngine.getId());
                }
            }
        });
    }

    @Override
    public List<String> getSchema(DatasourceDTO datasourceDTO) throws Exception {
        if (StringUtils.isNotEmpty(datasourceDTO.getConfiguration())) {
            datasourceDTO.setConfiguration(restoreConfiguration(datasourceDTO));
        }
        DatasourceRequest request = new DatasourceRequest();
        request.setDatasource(datasourceDTO);
        Provider provider = ProviderFactory.getProvider(datasourceDTO.getType());
        return provider.getSchema(request);
    }

    @Override
    public void validate(DatasourceDTO datasourceDTO) throws Exception {
        if (datasourceDTO == null || StringUtils.isBlank(datasourceDTO.getConfiguration())) {
            DEException.throwException(ResultCode.PARAM_IS_BLANK.code(), ResultCode.PARAM_IS_BLANK.message());
        }
        CoreDeEngine coreDeEngine = new CoreDeEngine();
        BeanUtils.copyBean(coreDeEngine, datasourceDTO);
        coreDeEngine.setConfiguration(restoreConfiguration(datasourceDTO));
        engineManage.validate(coreDeEngine, false);
    }

    /** Use the form representation on both sides of credential-preservation checks. */
    private String configurationForEdit(String type, String configuration) {
        if (type == null || StringUtils.isBlank(configuration)) {
            return configuration;
        }
        if ("dm".equals(type)) {
            return serializeDmConfiguration(configuration);
        }
        boolean knownJdbcType = switch (type) {
            case "mysql", "StarRocks", "h2", "oracle", "pg", "kingbase", "gaussdb", "sqlServer" -> true;
            default -> false;
        };
        if (!knownJdbcType) {
            return configuration;
        }
        Configuration editable;
        try {
            editable = switch (type) {
                case "mysql" -> JsonUtil.parseObject(configuration, Mysql.class);
                case "StarRocks" -> JsonUtil.parseObject(configuration, StarRocks.class);
                case "h2" -> JsonUtil.parseObject(configuration, H2.class);
                case "oracle" -> JsonUtil.parseObject(configuration, Oracle.class);
                case "pg" -> JsonUtil.parseObject(configuration, Pg.class);
                case "kingbase" -> JsonUtil.parseObject(configuration, Kingbase.class);
                case "gaussdb" -> JsonUtil.parseObject(configuration, GaussDB.class);
                case "sqlServer" -> JsonUtil.parseObject(configuration, Sqlserver.class);
                default -> null;
            };
        } catch (RuntimeException ignored) {
            throw DEException.getException("Failed to parse engine configuration");
        }
        if (editable == null) {
            throw DEException.getException("Failed to parse engine configuration");
        }
        // 历史 H2 配置可能仅保存 jdbcUrl；编辑页必填字段绑定的是 jdbc，这里回填以兼容旧配置。
        if ("h2".equalsIgnoreCase(type) && StringUtils.isBlank(editable.rawJdbc())
                && StringUtils.isNotBlank(editable.getJdbcUrl())) {
            editable.setJdbc(editable.getJdbcUrl());
        }
        return JdbcConfigurationSupport.serializeOrThrow(editable);
    }

    private String serializeDmConfiguration(String configuration) {
        try {
            com.fasterxml.jackson.databind.JsonNode node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(configuration);
            if (node == null || !node.isObject()) {
                throw DEException.getException("Failed to parse engine configuration");
            }
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(node);
        } catch (Exception ignored) {
            throw DEException.getException("Failed to parse engine configuration");
        }
    }

    private String restoreConfiguration(DatasourceDTO request) {
        String plain = new String(Base64.getDecoder().decode(request.getConfiguration()), java.nio.charset.StandardCharsets.UTF_8);
        CoreDeEngine stored = request.getId() == null ? null : coreDeEngineRepository.findById(request.getId()).orElse(null);
        // Type changes require fresh credentials, while preserving the existing engine-edit operation.
        String original = stored != null && stored.getType().equals(request.getType())
                ? configurationForEdit(stored.getType(), stored.getConfiguration()) : null;
        return ConfigurationCredentials.restore(plain, original);
    }

    @Override
    public void validateById(Long id) throws Exception {
        engineManage.validate(coreDeEngineRepository.findById(id).orElse(null), true);
    }

    @Override
    public boolean supportSetKey() throws Exception {
        List<CoreDeEngine> deEngines = coreDeEngineRepository.findAll();
        if (CollectionUtils.isEmpty(deEngines)) {
            return false;
        } else {
            return !deEngines.getFirst().getType().equalsIgnoreCase("h2");
        }

    }
}
