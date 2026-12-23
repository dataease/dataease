package io.dataease.extensions.datasource.vo;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** A query reference published as <id>.md with a title, a reading condition and a Markdown body. */
public record DatasourceAiTopic(String id, String title, String whenToRead, String body) {
    public static final int MAX_BYTES = 8192;
    private static final Pattern HEADER = Pattern.compile("# ([^\\n]+)\\n\\s*> ([^\\n]+)");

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
        return fromMarkdown(id, markdown, null);
    }

    // Older plugins supply the full body separately and may use the entire byte budget for it.
    static DatasourceAiTopic fromMarkdown(String id, String markdown, String legacyBody) {
        var text = markdown.replace("\r\n", "\n").strip();
        var header = HEADER.matcher(text);
        if (!header.lookingAt()) throw new IllegalArgumentException("Missing dialect topic metadata: " + id);
        return new DatasourceAiTopic(id, header.group(1).strip(), header.group(2).strip(),
                legacyBody == null ? text.substring(header.end()).strip() : legacyBody);
    }
}
