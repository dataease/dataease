package io.dataease.extensions.datasource.plugin;

import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceAiTopicCatalog;
import io.dataease.extensions.datasource.vo.DatasourceAiTopic;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.license.utils.JsonUtil;
import io.dataease.plugins.template.DataEasePlugin;
import io.dataease.plugins.vo.DataEasePluginVO;
import org.apache.commons.lang3.StringUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.ProtectionDomain;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

final class DatasourcePluginInfoLoader {

    private static final String PLUGIN_INFO_PATTERN = "^plugin/extensions.*\\.json$";
    private static final String TOPIC_DIRECTORY = "plugin/ai-dialect/";
    private static final Pattern TOPIC_HEADER = Pattern.compile("# [^\\r\\n]+\\R\\s*> ");
    private static final int MAX_CATALOG_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TOPICS = 4096;

    private DatasourcePluginInfoLoader() {
    }

    static DatasourceAiTopicCatalog loadTopics(DataEaseDatasourcePlugin plugin, String registeredType) {
        String displayName = registeredType;
        try {
            var location = plugin.getClass().getProtectionDomain().getCodeSource().getLocation();
            var file = new File(location.toURI());
            if (!file.isFile()) return DatasourceAiTopicCatalog.legacy(DatasourceAiDialect.fromConfig(plugin.getConfig()));
            try (var jar = new JarFile(file)) {
                var descriptor = readPluginInfo(jar, findPluginInfoEntry(jar));
                var config = JsonUtil.parseObject(JsonUtil.toJSONString(descriptor.get("config")).toString(), XpackPluginsDatasourceVO.class);
                if (!registeredType.equals(config.getType())) throw new IOException("Plugin type has changed");
                displayName = config.getName();
                return readTopics(jar, config);
            }
        } catch (Exception failure) {
            // A malformed optional reference only disables AI for this plugin.
            return DatasourceAiTopicCatalog.legacy(new DatasourceAiDialect(displayName, null, null, null, false));
        }
    }

    private static DatasourceAiTopicCatalog readTopics(JarFile jar, XpackPluginsDatasourceVO config) throws IOException {
        var published = new HashMap<String, DatasourceAiTopic>();
        var legacy = new HashMap<String, String>();
        var entries = jar.entries();
        int totalBytes = 0;
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            var path = entry.getName();
            if (entry.isDirectory() || !path.startsWith(TOPIC_DIRECTORY) || !path.endsWith(".md")) continue;
            String file = path.substring(TOPIC_DIRECTORY.length());
            if (file.contains("/")) continue;
            String id = file.substring(0, file.length() - 3);
            if (published.containsKey(id) || legacy.containsKey(id)) throw new IOException("Duplicate dialect topic: " + id);
            if (published.size() + legacy.size() >= MAX_TOPICS) throw new IOException("Too many dialect topics");
            byte[] bytes;
            try (var input = jar.getInputStream(entry)) {
                bytes = input.readNBytes(DatasourceAiTopic.MAX_BYTES + 1);
            }
            totalBytes += bytes.length;
            if (bytes.length > DatasourceAiTopic.MAX_BYTES || totalBytes > MAX_CATALOG_BYTES)
                throw new IOException("Oversized dialect reference: " + id);
            var text = decodeTopic(bytes, id);
            if (("date".equals(id) || "identifiers".equals(id)) && !TOPIC_HEADER.matcher(text).lookingAt()) {
                if (JsonUtil.toJSONString(text).toString().getBytes(StandardCharsets.UTF_8).length > DatasourceAiTopic.MAX_BYTES)
                    throw new IOException("Oversize serialized legacy topic: " + id);
                legacy.put(id, text);
            } else {
                published.put(id, DatasourceAiTopic.parse(id, text));
            }
        }
        var descriptor = new DatasourceAiDialect(config.getName(), config.getAiSqlBaseDialect(),
                published.containsKey("identifiers") ? published.get("identifiers").body() : legacy.get("identifiers"),
                published.containsKey("date") ? published.get("date").body() : legacy.get("date"), true);
        return new DatasourceAiTopicCatalog(descriptor, published);
    }

    private static String decodeTopic(byte[] bytes, String id) throws IOException {
        String contents = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().strip();
        if (contents.isBlank() || contents.chars().anyMatch(c -> Character.isISOControl(c) && c != '\t' && c != '\n' && c != '\r'))
            throw new IOException("Invalid text in dialect topic: " + id);
        return contents;
    }

    public static DataEasePluginVO load(DataEasePlugin plugin) {
        ProtectionDomain protectionDomain = plugin.getClass().getProtectionDomain();
        try {
            URI uri = protectionDomain.getCodeSource().getLocation().toURI();
            File file = new File(uri);
            if (!file.isFile()) {
                return plugin.getPluginInfo();
            }
            try (JarFile jarFile = new JarFile(file)) {
                JarEntry pluginInfoEntry = findPluginInfoEntry(jarFile);
                Map<String, Object> pluginInfo = readPluginInfo(jarFile, pluginInfoEntry);
                String moduleName = readModuleName(pluginInfo);
                String icon = readIcon(jarFile, moduleName);
                pluginInfo.put("icon", icon);
                pluginInfo.put("config", JsonUtil.toJSONString(pluginInfo.get("config")));
                return JsonUtil.parseObject(JsonUtil.toJSONString(pluginInfo).toString(), DataEasePluginVO.class);
            }
        } catch (Exception e) {
            DEException.throwException(e);
            return null;
        }
    }

    private static JarEntry findPluginInfoEntry(JarFile jarFile) {
        Enumeration<JarEntry> entries = jarFile.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();
            if (entry.getName().matches(PLUGIN_INFO_PATTERN)) {
                return entry;
            }
        }
        DEException.throwException("插件缺失描述文件[extensions-*.json]");
        return null;
    }

    private static Map<String, Object> readPluginInfo(JarFile jarFile, JarEntry pluginInfoEntry) throws Exception {
        try (InputStream inputStream = jarFile.getInputStream(pluginInfoEntry)) {
            Map<String, Object> pluginInfo = JsonUtil.parseObject(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8), Map.class);
            if (pluginInfo == null || pluginInfo.isEmpty()) {
                DEException.throwException("插件描述文件[extensions-*.json]内容为空");
            }
            return pluginInfo;
        }
    }

    private static String readModuleName(Map<String, Object> pluginInfo) {
        Object moduleName = pluginInfo.get("moduleName");
        if (moduleName == null || StringUtils.isBlank(moduleName.toString())) {
            DEException.throwException("插件描述文件[extensions-*.json]中缺失moduleName描述");
        }
        return moduleName.toString();
    }

    private static String readIcon(JarFile jarFile, String moduleName) throws Exception {
        String iconPath = String.format("plugin/%s.svg", moduleName);
        JarEntry iconEntry = jarFile.getJarEntry(iconPath);
        if (iconEntry == null) {
            DEException.throwException(String.format("插件缺失图标文件[%s]", iconPath));
        }
        try (InputStream inputStream = jarFile.getInputStream(iconEntry)) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
