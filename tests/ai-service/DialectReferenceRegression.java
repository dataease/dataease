package io.dataease.ai.dialect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Synthetic resources live only on this regression JVM's temporary classpath. */
public class DialectReferenceRegression {
    public static void main(String[] args) throws IOException {
        Path root = Path.of(args[0], "ai/prompts/dialects");
        String example = "SELECT data #>> '{shared,title}', '{month_bucket,label}'::text[] FROM orders";
        write(root, "shared/probe/common.md", example);
        write(root, "shared/probe/nested.md", "{{shared:probe/common}}");
        write(root, "shared/probe/empty.md", "  ");
        write(root, "shared/probe/month.sql", "{{month_bucket}}");
        write(root, "probe/month-bucket.sql", "{{shared:probe/month}}");
        for (String reference : List.of("{{shared:probe/missing}}", "{{shared:probe/empty}}",
                "{{shared:probe/nested}}", "{{ shared:probe/common}}", "{{SHARED:probe/common}}",
                "{shared:probe/common}}", "inline {{shared:probe/common}}", "{{month_bucket}}")) {
            topic(root, "topics", reference);
            try {
                DialectTopics.builtIn("probe");
                throw new AssertionError("Published an incomplete topic for " + reference);
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().contains("probe")) throw expected;
            }
        }
        topic(root, "topics", "{{shared:probe/common}}\nBase only");
        topic(root, "variants/new", "{{shared:probe/common}}\nNew only");
        var base = DialectTopics.builtIn("probe");
        var version = DialectTopics.builtIn("probe", List.of("new"));
        if (!(example + "\nBase only").equals(base.get("example").body())
                || !(example + "\nNew only").equals(version.get("example").body()))
            throw new AssertionError("The same fragment must preserve each version's local text");
        System.out.println("PASS dialect references reject incomplete topics and preserve version overrides");
    }

    private static void topic(Path root, String directory, String body) throws IOException {
        write(root, "probe/" + directory + "/example.md", "# Example\n> Read for examples.\n\n" + body);
    }

    private static void write(Path root, String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }
}
