package io.dataease.api.spreadsheet.dto;

import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import org.apache.commons.io.input.SequenceReader;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/** 仅供电子表格导出使用。对外仍是 JSON 字符串，提交时按段校验和保存原文。 */
@JsonDeserialize(using = SpreadsheetExportText.Deserializer.class)
public final class SpreadsheetExportText {
    private volatile List<String> parts;

    private SpreadsheetExportText(List<String> parts) {
        this.parts = parts;
    }

    public static SpreadsheetExportText of(String value) {
        return value == null ? null : new SpreadsheetExportText(List.of(value));
    }

    /** 在读取事务内分段保存原文，按解码后的字符数执行与请求体相同的长度限制。 */
    public static SpreadsheetExportText readFrom(Reader reader, StreamReadConstraints limits) throws IOException {
        var parts = new ArrayList<String>();
        char[] buffer = new char[32 * 1024];
        int length = 0;
        int count;
        while ((count = reader.read(buffer)) != -1) {
            length = Math.addExact(length, count);
            limits.validateStringLength(length);
            parts.add(new String(buffer, 0, count));
        }
        return parts.isEmpty() ? null : new SpreadsheetExportText(parts);
    }

    public Reader openReader() {
        var segments = parts;
        if (segments.size() == 1) {
            return new StringReader(segments.getFirst());
        }
        return new SequenceReader(segments.stream().map(StringReader::new).toList());
    }

    public void writeTo(Writer writer) throws IOException {
        for (String part : parts) {
            writer.write(part);
        }
    }

    public int length() {
        int length = 0;
        for (String part : parts) {
            length = Math.addExact(length, part.length());
        }
        return length;
    }

    @JsonValue
    public String text() {
        var segments = parts;
        if (segments.size() == 1) {
            return segments.getFirst();
        }
        // 历史任务可能逐行访问原文。首次拼接后释放分段，避免同时长期持有两份工作簿。
        String value = String.join("", segments);
        parts = List.of(value);
        return value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SpreadsheetExportText value) || length() != value.length()) {
            return false;
        }
        // 请求和数据库的分段边界不同，逐段比较，避免把任意一侧拼接成整簿字符串。
        var right = value.parts.iterator();
        String segment = "";
        int offset = 0;
        for (String part : parts) {
            int start = 0;
            while (start < part.length()) {
                if (offset == segment.length()) {
                    segment = right.next();
                    offset = 0;
                }
                int count = Math.min(part.length() - start, segment.length() - offset);
                if (!part.regionMatches(start, segment, offset, count)) {
                    return false;
                }
                start += count;
                offset += count;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        // 与 String 的散列值一致，避免日志和集合操作触发整簿拼接。
        int hash = 0;
        for (String part : parts) {
            for (int i = 0; i < part.length(); i++) {
                hash = 31 * hash + part.charAt(i);
            }
        }
        return hash;
    }

    public static final class Deserializer extends JsonDeserializer<SpreadsheetExportText> {
        @Override
        public SpreadsheetExportText deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return of(StringDeserializer.instance.deserialize(parser, context));
            }
            // Jackson 已处理转义和 Unicode。直接取各段，避免构造整簿的 StringBuilder 和 UTF-16 副本。
            var parts = new ArrayList<String>();
            int length = parser.getText(new Writer() {
                @Override
                public void write(char[] chars, int offset, int count) {
                    if (count > 0) {
                        parts.add(new String(chars, offset, count));
                    }
                }

                @Override
                public void flush() {}

                @Override
                public void close() {}
            });
            parser.streamReadConstraints().validateStringLength(length);
            if (parts.stream().allMatch(String::isBlank)) {
                return null;
            }
            return new SpreadsheetExportText(parts);
        }
    }
}
