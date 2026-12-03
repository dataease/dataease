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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Installed application resources are immutable for the lifetime of the host classloader. */
final class DialectTopics {
    private static final Map<String, Map<String, DatasourceAiTopic>> CATALOGS = new ConcurrentHashMap<>();
    private static final PathMatchingResourcePatternResolver RESOURCES =
            new PathMatchingResourcePatternResolver(DialectTopics.class.getClassLoader());
    private static final Pattern SHARED_REFERENCE = Pattern.compile(
            "(?m)^\\h*\\{\\{shared:([a-z][a-z0-9-]*/[a-z][a-z0-9-]*)}}\\h*$");
    // A single pair of braces can also be a PostgreSQL array or JSON path literal.
    private static final Pattern UNRESOLVED_REFERENCE = Pattern.compile(
            "(?i)\\{\\{\\s*(?:shared|month_bucket)|\\{\\s*(?:shared\\s*:[^{}]*|shared|month_bucket)\\s*}}");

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
            if (!resource.exists()) return null;
            String expression = resource.getContentAsString(StandardCharsets.UTF_8).strip();
            return complete(expandShared(expression, ".sql", resource.getPath()), resource.getPath());
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read monthly SQL expression for " + adapter, failure);
        }
    }

    private static String readShared(String file, String origin) throws IOException {
        var matches = RESOURCES.getResources("classpath*:ai/prompts/dialects/shared/" + file);
        if (matches.length != 1)
            throw new IllegalStateException("Expected one shared dialect resource " + file + " for " + origin
                    + ", found " + matches.length);
        String content = matches[0].getContentAsString(StandardCharsets.UTF_8).strip();
        if (content.isEmpty()) throw new IllegalStateException("Empty shared dialect resource " + file + " for " + origin);
        return content;
    }

    private static String expandShared(String source, String extension, String origin) throws IOException {
        if (!source.contains("{{shared")) return source;
        // Expand one level. A product's month expression is substituted only after its topic is assembled.
        var reference = SHARED_REFERENCE.matcher(source);
        var result = new StringBuilder();
        while (reference.find()) {
            String fragment = readShared(reference.group(1) + extension, origin);
            reference.appendReplacement(result, Matcher.quoteReplacement(fragment));
        }
        reference.appendTail(result);
        return result.toString();
    }

    private static String complete(String text, String origin) {
        if (text.isBlank() || UNRESOLVED_REFERENCE.matcher(text).find())
            throw new IllegalStateException("Empty content or unresolved dialect reference in " + origin);
        return text;
    }

    private static Map<String, DatasourceAiTopic> load(String adapter, String directory) {
        var topics = new TreeMap<String, DatasourceAiTopic>();
        try {
            for (var resource : RESOURCES.getResources("classpath*:ai/prompts/dialects/" + adapter + "/" + directory + "/*.md")) {
                String file = resource.getFilename();
                String id = file.substring(0, file.length() - ".md".length());
                String origin = adapter + "/" + directory + "/" + file;
                String markdown = resource.getContentAsString(StandardCharsets.UTF_8);
                if ("{{shared}}".equals(markdown.strip())) markdown = readShared(file, origin);
                markdown = expandShared(markdown, ".md", origin);
                if (markdown.contains("{{month_bucket}}")) {
                    String bucket = monthBucket(adapter);
                    if (bucket == null) throw new IllegalStateException("Missing monthly expression for " + adapter);
                    markdown = markdown.replace("{{month_bucket}}", bucket);
                }
                if (topics.putIfAbsent(id, DatasourceAiTopic.parse(id, complete(markdown, origin))) != null)
                    throw new IllegalStateException("Duplicate dialect topic: " + adapter + "/" + directory + "/" + id);
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read dialect topics for " + adapter + "/" + directory, failure);
        }
        return Collections.unmodifiableSortedMap(topics);
    }
}
