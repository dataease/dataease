package io.dataease.extensions.datasource.factory;

import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.plugin.DataEaseDatasourcePlugin;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.utils.SpringContextUtil;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceAiTopicCatalog;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.license.utils.LogUtil;
import io.dataease.plugins.factory.DataEasePluginFactory;

import org.springframework.beans.BeanUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @Author Junjun
 */
public class ProviderFactory {

    public static Provider getProvider(String type) throws DEException {
        if (type.equalsIgnoreCase("es")) {
            return SpringContextUtil.getApplicationContext().getBean("esProvider", Provider.class);
        }
        if (isCalciteDatasource(type)) {
            return SpringContextUtil.getApplicationContext().getBean("calciteProvider", Provider.class);
        }
        Provider instance = getInstance(type);
        if (instance == null) {
            DEException.throwException("插件异常，请检查插件");
        }
        return instance;
    }

    /**
     * 判断数据源是否由内置 Calcite Provider 处理，不依赖请求或插件许可上下文。
     */
    public static boolean isCalciteDatasource(String type) {
        return !"es".equalsIgnoreCase(type) && Arrays.stream(DatasourceConfiguration.DatasourceType.values())
                .anyMatch(datasourceType -> datasourceType.getType().equals(type));
    }

    public static Provider getDefaultProvider() {
        return SpringContextUtil.getApplicationContext().getBean("calciteProvider", Provider.class);
    }


    private record Registration(DataEaseDatasourcePlugin plugin, XpackPluginsDatasourceVO config, DatasourceAiTopicCatalog catalog) {}

    private static final Map<String, Registration> templateMap = new ConcurrentHashMap<>();

    public static Provider getInstance(String type) {
        if (!LicenseUtil.licenseValid()) DEException.throwException("插件功能只对企业版本可用！");
        var registration = templateMap.get(type);
        return registration == null ? null : registration.plugin();
    }

    public static DatasourceAiDialect getRegisteredAiDialect(String type) {
        var registration = templateMap.get(type);
        if (registration == null) return null;
        if (!LicenseUtil.licenseValid()) DEException.throwException("插件功能只对企业版本可用！");
        return registration.catalog().dialect();
    }

    /** Only attach JAR topics to the same descriptor selected by the caller's visible registry. */
    public static DatasourceAiTopicCatalog aiTopicCatalog(String type, DatasourceAiDialect selected) {
        var registration = templateMap.get(type);
        if (registration == null || registration.catalog().dialect() != selected) return DatasourceAiTopicCatalog.legacy(selected);
        if (!LicenseUtil.licenseValid()) DEException.throwException("插件功能只对企业版本可用！");
        return registration.catalog();
    }

    public static void loadPlugin(String type, DataEaseDatasourcePlugin plugin) {
        if (!LicenseUtil.licenseValid()) DEException.throwException("插件功能只对企业版本可用！");
        templateMap.computeIfAbsent(type, key -> {
            try {
                String moduleName = plugin.getPluginMetadata().getModuleName();
                var config = copyConfig(plugin.getConfig());
                config.setType(key);
                var reference = plugin.readAiTopicCatalog(key);
                DataEasePluginFactory.loadTemplate(moduleName, plugin);
                return new Registration(plugin, config, reference);
            } catch (Exception e) {
                LogUtil.error(e.getMessage(), new Throwable(e));
                DEException.throwException(e);
                return null;
            }
        });
    }

    public static List<XpackPluginsDatasourceVO> getDsConfigList() {
        if (!LicenseUtil.licenseValid()) DEException.throwException("插件功能只对企业版本可用！");
        return templateMap.values().stream().map(registration -> copyConfig(registration.config())).toList();
    }

    private static XpackPluginsDatasourceVO copyConfig(XpackPluginsDatasourceVO original) {
        var copy = new XpackPluginsDatasourceVO();
        BeanUtils.copyProperties(original, copy);
        if (original.getStaticMap() != null) copy.setStaticMap(new HashMap<>(original.getStaticMap()));
        return copy;
    }
}
