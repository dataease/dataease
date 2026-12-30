package io.dataease.ai.scene.datasource;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.async.ByteArrayFeeder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.util.TokenBuffer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Only publish complete JSON values. The scene independently validates the full response before writing. */
final class MetadataPreview implements Consumer<String> {
    private final ObjectMapper json;
    private final java.util.function.BiConsumer<String, String> publish;
    private final JsonParser parser;
    private final boolean semantic;
    private final StringBuilder body = new StringBuilder();
    private String summary;
    private String array;
    private TokenBuffer row;
    private int depth;
    private boolean disabled;
    private String pending = "";

    MetadataPreview(ObjectMapper json, java.util.function.BiConsumer<String, String> publish, boolean semantic) {
        this.json = json;
        this.publish = publish;
        this.semantic = semantic;
        try {
            parser = json.getFactory().createNonBlockingByteArrayParser();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }

    }

    @Override
    public void accept(String part) {
        if (disabled || body.length() >= 16000) return;
        String text = pending + part;
        pending = "";
        if (!text.isEmpty() && Character.isHighSurrogate(text.charAt(text.length() - 1))) {
            pending = text.substring(text.length() - 1);
            text = text.substring(0, text.length() - 1);
        }
        if (text.isEmpty()) return;
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try {
            ((ByteArrayFeeder) parser.getNonBlockingInputFeeder()).feedInput(bytes, 0, bytes.length);
            int previous = body.length();
            String oldSummary = summary;
            JsonToken token;
            while ((token = parser.nextToken()) != JsonToken.NOT_AVAILABLE && token != null) {
                if (token.isStructEnd()) depth--;
                if (depth == 1 && token == JsonToken.START_ARRAY) array = parser.currentName();
                if (depth == 1 && token == JsonToken.VALUE_STRING) {
                    if ("summary".equals(parser.currentName()) && parser.getTextLength() <= 1000) {
                        summary = parser.getText();
                    }
                    if (semantic && "description".equals(parser.currentName())) body.append('\n').append(parser.getText());
                }
                if (depth == 2 && token == JsonToken.START_OBJECT && (semantic ? "fields" : "relations").equals(array)) {
                    row = new TokenBuffer(json, false);
                }
                if (row != null) {
                    row.copyCurrentEvent(parser);
                    if (depth == 2 && token == JsonToken.END_OBJECT) {
                        try (var reader = row.asParser()) {
                            append(json.readTree(reader));
                        }
                        row = null;
                    }
                }
                if (token.isStructStart()) depth++;
            }
            if (body.length() > 16000) {
                body.setLength(16000);
                if (Character.isHighSurrogate(body.charAt(body.length() - 1))) body.setLength(body.length() - 1);
            }
            if (previous != body.length() || oldSummary != summary) {
                publish.accept(summary, body.toString().stripLeading());
            }
        } catch (IOException invalid) {
            // Fenced or malformed JSON can still be handled by the final response parser.
            disabled = true;
        }
    }

    private void append(JsonNode item) {
        if (semantic) {
            body.append('\n').append(item.path("fieldName").asText("")).append("  ")
                    .append(item.path("businessName").asText("")).append("  ")
                    .append(item.path("description").asText(""));
            return;
        }
        if (!body.isEmpty()) body.append("\n\n");
        body.append(item.path("leftTable").asText("")).append(" ↔ ").append(item.path("rightTable").asText(""));
        for (var condition : item.path("conditions")) {
            body.append('\n').append(condition.path("leftField").asText("")).append(" = ")
                    .append(condition.path("rightField").asText(""));
        }
        body.append('\n').append(item.path("description").asText(""));
    }
}
