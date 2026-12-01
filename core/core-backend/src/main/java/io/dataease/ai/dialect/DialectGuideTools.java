package io.dataease.ai.dialect;

import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.AiTool;
import io.dataease.extensions.datasource.vo.DatasourceAiTopic;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class DialectGuideTools {
    private static final int PAGE_SIZE = 8;

    private DialectGuideTools() { }

    public static <C> AiTool<C> list(Function<C, AiQueryDialect.Dialect> authorizedDialect) {
        return new AiTool<>(AiTool.readOnly("tools/editor.md", "list_dialect_topics", "query", "offset"),
                (scope, args, active, deadline) -> directory(authorizedDialect.apply(scope), args));
    }

    public static <C> AiTool<C> read(Function<C, AiQueryDialect.Dialect> authorizedDialect) {
        return new AiTool<>(AiTool.readOnly("tools/editor.md", "read_dialect_guide", "topic"),
                (scope, args, active, deadline) -> article(authorizedDialect.apply(scope), args.get("topic")));
    }

    private static String directory(AiQueryDialect.Dialect dialect, Map<String, String> args) {
        if (dialect.modelOnly()) return AiToolProtocol.result(Map.of("dialect", dialect.displayName(),
                "status", "NO_DIALECT_REFERENCE", "topics", java.util.List.of()));
        if (!dialect.supported()) return unavailable(dialect, "UNSUPPORTED_DIALECT");
        String query = args.get("query").strip().toLowerCase(Locale.ROOT);
        if (query.length() > 128 || !args.get("offset").matches("[0-9]{1,9}")) throw AiErrors.error("invalid");
        int offset = Integer.parseInt(args.get("offset"));
        var topics = dialect.topics().values().stream();
        if (!"*".equals(query)) {
            var function = Pattern.compile("(?i)(?<![a-z0-9_])" + Pattern.quote(query) + "(?![a-z0-9_])");
            var heading = Pattern.compile("(?im)^#{2,6} [^\\n]*" + function.pattern());
            record Match(DatasourceAiTopic topic, int rank) { }
            topics = topics.map(topic -> new Match(topic, rank(topic, query, function, heading)))
                    .filter(match -> match.rank() < 5)
                    .sorted(Comparator.comparingInt(Match::rank).thenComparing(match -> match.topic().id()))
                    .map(Match::topic);
        }
        var matches = topics.skip(offset).limit(PAGE_SIZE + 1).toList();
        var page = new LinkedHashMap<String, Object>();
        page.put("dialect", dialect.displayName());
        page.put("topics", matches.stream().limit(PAGE_SIZE).map(topic -> Map.of(
                "id", topic.id(), "title", topic.title(), "whenToRead", topic.whenToRead())).toList());
        if (matches.size() > PAGE_SIZE) page.put("nextOffset", offset + PAGE_SIZE);
        return AiToolProtocol.result(page);
    }

    private static int rank(DatasourceAiTopic topic, String query, Pattern function, Pattern heading) {
        if (query.equals(topic.id())) return 0;
        if (function.matcher(topic.title()).find() || function.matcher(topic.whenToRead()).find()
                || heading.matcher(topic.body()).find()) return 1;
        if (topic.id().contains(query) || topic.title().toLowerCase(Locale.ROOT).contains(query)
                || topic.whenToRead().toLowerCase(Locale.ROOT).contains(query)) return 2;
        if (function.matcher(topic.body()).find()) return 3;
        return topic.body().toLowerCase(Locale.ROOT).contains(query) ? 4 : 5;
    }

    private static String article(AiQueryDialect.Dialect dialect, String id) {
        if (dialect.modelOnly()) return unavailable(dialect, "NO_DIALECT_REFERENCE");
        if (!dialect.supported()) return unavailable(dialect, "UNSUPPORTED_DIALECT");
        var topic = dialect.topics().get(id);
        if (topic == null) return unavailable(dialect, "UNKNOWN_TOPIC");
        // Preserve the date tool's original response field for sessions using that topic.
        return AiToolProtocol.result(Map.of("dialect", dialect.displayName(), "topic", id,
                "date".equals(id) ? "date" : "body", topic.body()));
    }

    private static String unavailable(AiQueryDialect.Dialect dialect, String status) {
        return AiToolProtocol.result(Map.of("dialect", dialect.displayName(), "status", status));
    }
}
