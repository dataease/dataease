package io.dataease.ai.dialect;

import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.tool.AiTool;
import io.dataease.extensions.datasource.vo.DatasourceAiTopic;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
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
                "status", "NO_DIALECT_REFERENCE", "topics", List.of()));
        if (!dialect.supported()) return unavailable(dialect, "UNSUPPORTED_DIALECT");
        String query = args.get("query").strip().toLowerCase(Locale.ROOT);
        if (query.length() > 128 || !args.get("offset").matches("[0-9]{1,9}")) throw AiToolProtocol.invalidArgumentValue();
        int offset = Integer.parseInt(args.get("offset"));
        var topics = dialect.topics().values().stream();
        if (!"*".equals(query)) {
            var terms = Arrays.stream(query.split("[\\s,，、]+")).filter(s -> !s.isBlank()).distinct().map(Term::of).toList();
            var phrase = terms.size() > 1 ? Pattern.compile(Term.bounded(query.replaceAll("\\s+", " "))) : null;
            topics = topics.map(topic -> match(topic, terms, phrase))
                    .filter(match -> match.hits() > 0)
                    .sorted(Comparator.comparing((Match match) -> match.topic().id().equals(query))
                            .thenComparing(Match::phrase).thenComparingInt(Match::words)
                            .thenComparingInt(Match::prominent).thenComparingInt(Match::hints)
                            .thenComparingInt(Match::hits).reversed()
                            .thenComparing(match -> match.topic().id()))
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

    private record Term(String text, Pattern word, Pattern marked, boolean numeric) {
        private static String bounded(String text) {
            return "(?<![a-z0-9_])" + Pattern.quote(text) + "(?![a-z0-9_])";
        }

        static Term of(String text) {
            String name = bounded(text);
            return new Term(text, Pattern.compile(name), Pattern.compile("(?m)(?:^ {0,3}#{2,6}\\h+[^\\n]*|`)" + name),
                    text.chars().allMatch(Character::isDigit));
        }
    }

    private record Match(DatasourceAiTopic topic, boolean phrase, int words, int prominent, int hints, int hits) { }

    private static Match match(DatasourceAiTopic topic, List<Term> terms, Pattern phrase) {
        String title = topic.title().toLowerCase(Locale.ROOT);
        String when = topic.whenToRead().toLowerCase(Locale.ROOT);
        String body = topic.body().toLowerCase(Locale.ROOT);
        int words = 0, prominent = 0, hints = 0, hits = 0;
        for (var term : terms) {
            String text = term.text();
            if (!topic.id().contains(text) && !title.contains(text) && !when.contains(text) && !body.contains(text)) continue;
            hits++;
            // A page size alone should not match a query such as OFFSET 2 ROWS.
            if (term.numeric()) continue;
            var word = term.word();
            boolean inTitle = word.matcher(title).find();
            boolean inHint = word.matcher(when).find();
            if (!inTitle && !inHint && !word.matcher(body).find()) continue;
            words++;
            if (inTitle || term.marked().matcher(body).find()) prominent++;
            if (inHint || word.matcher(topic.id()).find()) hints++;
        }
        // Keep partial matches across topics, but require all terms for substring-only hits.
        if (words == 0 && hits < terms.size()) hits = 0;
        boolean exact = phrase != null && (phrase.matcher(title).find() || phrase.matcher(when).find() || phrase.matcher(body).find());
        return new Match(topic, exact, words, prominent, hints, hits);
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
