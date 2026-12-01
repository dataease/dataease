package io.dataease.extensions.datasource.vo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Immutable registration snapshot. The five-component descriptor remains available to older clients. */
public record DatasourceAiTopicCatalog(DatasourceAiDialect dialect, Map<String, DatasourceAiTopic> published) {
    public DatasourceAiTopicCatalog {
        published = Map.copyOf(published);
    }

    public static DatasourceAiTopicCatalog legacy(DatasourceAiDialect dialect) {
        return new DatasourceAiTopicCatalog(dialect, Map.of());
    }

    public boolean supportsIndependentDialect() {
        return !published.isEmpty() || dialect.identifiers() != null && dialect.date() != null;
    }

    public Map<String, DatasourceAiTopic> topics() {
        var topics = new HashMap<>(published);
        if (dialect.identifiers() != null && !topics.containsKey("identifiers")) {
            topics.put("identifiers", legacyTopic("identifiers", dialect.identifiers()));
        }
        if (dialect.date() != null && !topics.containsKey("date")) {
            topics.put("date", legacyTopic("date", dialect.date()));
        }
        return Map.copyOf(topics);
    }

    private static DatasourceAiTopic legacyTopic(String id, String body) {
        String resource = "/ai/prompts/legacy-dialect/" + id + ".md";
        try (var input = DatasourceAiTopicCatalog.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing legacy dialect metadata: " + resource);
            return DatasourceAiTopic.fromMarkdown(id, new String(input.readAllBytes(), StandardCharsets.UTF_8), body);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read legacy dialect metadata: " + resource, failure);
        }
    }
}
