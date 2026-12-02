package io.dataease.ai.dialect;

import io.dataease.extensions.datasource.vo.DatasourceAiTopic;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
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
        return CATALOGS.computeIfAbsent(adapter, key -> load(key, "topics"));
    }

    static Map<String, DatasourceAiTopic> builtIn(String adapter, List<String> profiles) {
        var base = builtIn(adapter);
        if (profiles.isEmpty()) return base;
        var effective = new TreeMap<>(base);
        var replaced = new HashSet<String>();
        for (String profile : profiles) {
            var replacements = load(adapter, "variants/" + profile);
            if (replacements.isEmpty()) throw new IllegalStateException("Missing dialect profile: " + adapter + "/" + profile);
            for (var topic : replacements.values()) {
                String id = topic.id();
                if (!base.containsKey(id) || !replaced.add(id))
                    throw new IllegalStateException("Missing or multiply overridden base topic: " + adapter + "/" + profile + "/" + id);
                effective.put(id, topic);
            }
        }
        return Collections.unmodifiableSortedMap(effective);
    }

    static String monthBucket(String adapter) {
        var resource = new ClassPathResource("ai/prompts/dialects/" + adapter + "/month-bucket.sql", DialectTopics.class.getClassLoader());
        try {
            return resource.exists() ? resource.getContentAsString(StandardCharsets.UTF_8).strip() : null;
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read monthly SQL expression for " + adapter, failure);
        }
    }

    private static Map<String, DatasourceAiTopic> load(String adapter, String directory) {
        var topics = new TreeMap<String, DatasourceAiTopic>();
        try {
            for (var resource : RESOURCES.getResources("classpath*:ai/prompts/dialects/" + adapter + "/" + directory + "/*.md")) {
                String file = resource.getFilename();
                String id = file.substring(0, file.length() - ".md".length());
                String markdown = resource.getContentAsString(StandardCharsets.UTF_8);
                if ("{{shared}}".equals(markdown.strip())) {
                    var shared = RESOURCES.getResources("classpath*:ai/prompts/dialects/shared/" + file);
                    if (shared.length != 1)
                        throw new IllegalStateException("Expected one shared dialect topic for "
                                + adapter + "/" + directory + "/" + id + ", found " + shared.length);
                    markdown = shared[0].getContentAsString(StandardCharsets.UTF_8);
                }
                if (markdown.contains("{{month_bucket}}")) {
                    String bucket = monthBucket(adapter);
                    if (bucket == null) throw new IllegalStateException("Missing monthly expression for " + adapter);
                    markdown = markdown.replace("{{month_bucket}}", bucket);
                }
                if (topics.putIfAbsent(id, DatasourceAiTopic.parse(id, markdown)) != null)
                    throw new IllegalStateException("Duplicate dialect topic: " + adapter + "/" + directory + "/" + id);
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read dialect topics for " + adapter + "/" + directory, failure);
        }
        return Collections.unmodifiableSortedMap(topics);
    }
}
