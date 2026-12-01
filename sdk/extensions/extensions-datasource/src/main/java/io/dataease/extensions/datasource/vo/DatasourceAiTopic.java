package io.dataease.extensions.datasource.vo;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** A query reference published as <id>.md with a title, a reading condition and a Markdown body. */
public record DatasourceAiTopic(String id, String title, String whenToRead, String body) {
    public static final int MAX_BYTES = 8192;
    private static final Pattern MARKDOWN = Pattern.compile("# ([^\\n]+)\\n\\s*> ([^\\n]+)\\n(.+)", Pattern.DOTALL);

    public DatasourceAiTopic {
        if (id == null || !id.matches("[a-z][a-z0-9-]{0,95}") || title == null || title.isBlank() || title.length() > 128
                || whenToRead == null || whenToRead.isBlank() || whenToRead.length() > 384
                || body == null || body.isBlank() || body.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES
                || body.chars().anyMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t'))
            throw new IllegalArgumentException("Invalid dialect topic");
    }

    public static DatasourceAiTopic parse(String id, String markdown) {
        if (markdown.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IllegalArgumentException("Oversized dialect topic: " + id);
        var article = MARKDOWN.matcher(markdown.replace("\r\n", "\n").strip());
        if (!article.matches()) throw new IllegalArgumentException("Missing dialect topic metadata: " + id);
        return new DatasourceAiTopic(id, article.group(1).strip(), article.group(2).strip(), article.group(3).strip());
    }
}
