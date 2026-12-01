package io.dataease.ai.dialect;

import io.dataease.extensions.datasource.vo.DatasourceAiTopic;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** Installed application resources are immutable for the lifetime of the host classloader. */
final class DialectTopics {
    private static final Map<String, Map<String, DatasourceAiTopic>> CATALOGS = new ConcurrentHashMap<>();
    private static final PathMatchingResourcePatternResolver RESOURCES =
            new PathMatchingResourcePatternResolver(DialectTopics.class.getClassLoader());

    private DialectTopics() { }

    static Map<String, DatasourceAiTopic> builtIn(String adapter) {
        if (!adapter.matches("[a-z][a-z0-9-]*")) return Map.of();
        return CATALOGS.computeIfAbsent(adapter, DialectTopics::load);
    }

    static String monthBucket(String adapter) {
        var resource = new ClassPathResource("ai/prompts/dialects/" + adapter + "/month-bucket.sql", DialectTopics.class.getClassLoader());
        try {
            return resource.exists() ? resource.getContentAsString(StandardCharsets.UTF_8).strip() : null;
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read monthly SQL expression for " + adapter, failure);
        }
    }

    private static Map<String, DatasourceAiTopic> load(String adapter) {
        var topics = new TreeMap<String, DatasourceAiTopic>();
        try {
            for (var resource : RESOURCES.getResources("classpath*:ai/prompts/dialects/" + adapter + "/topics/*.md")) {
                String file = resource.getFilename();
                String id = file.substring(0, file.length() - ".md".length());
                String markdown = resource.getContentAsString(StandardCharsets.UTF_8);
                if (markdown.contains("{{month_bucket}}")) {
                    String bucket = monthBucket(adapter);
                    if (bucket == null) throw new IllegalStateException("Missing monthly expression for " + adapter);
                    markdown = markdown.replace("{{month_bucket}}", bucket);
                }
                if (topics.putIfAbsent(id, DatasourceAiTopic.parse(id, markdown)) != null)
                    throw new IllegalStateException("Duplicate dialect topic: " + adapter + "/" + id);
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read dialect topics for " + adapter, failure);
        }
        return Collections.unmodifiableSortedMap(topics);
    }
}
