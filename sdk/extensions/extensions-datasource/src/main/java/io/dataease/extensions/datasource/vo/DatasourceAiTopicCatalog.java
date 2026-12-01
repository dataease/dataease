package io.dataease.extensions.datasource.vo;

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
            topics.put("identifiers", new DatasourceAiTopic("identifiers", "引用表名与列名",
                    "使用物理名称、大小写或限定表名时读。", dialect.identifiers()));
        }
        if (dialect.date() != null && !topics.containsKey("date")) {
            topics.put("date", new DatasourceAiTopic("date", "日期与月份",
                    "分组自然年月或提取月份数字时读。", dialect.date()));
        }
        return Map.copyOf(topics);
    }
}
