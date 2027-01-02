package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ai.conversation.AiConversationDtos.TableEvidence;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.regex.Pattern;

/** Only the author's current text supplies values. Neither tool arguments nor previous turns are inputs. */
final class DatasetSqlLiterals {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?iu)pass(?:word|wd|port|[ _-]?code|phrase)|pwd|secret|credential|token|auth(?!ors?\\b)|cookie|session|bearer|(?:api|private|access)[ _-]?key"
                    + "|e[ _-]?mail|phone|mobile|address|contact|ssn|identity|id[ _-]?card|bank|credit|card[ _-]?no"
                    + "|(?:user|person|full|first|last|real|given|family)[ _-]?name|account|sensitive|confidential|\\bsk-"
                    + "|(?:^|[^a-z])(?:uid|ip|uuid|iban|pin|otp|cvv|hash|pii|login)(?:[^a-z]|$)"
                    + "|密[码碼钥鑰]|口令|令牌|凭证|憑證|验证码|驗證碼|身份[证證]|[证證]件|[护護]照|[账帐帳][号號户戶]|用[户戶]名|使用者名"
                    + "|[银銀]行卡|信用卡|手[机機]|电话|電話|[邮郵][箱件]|地址|住址|姓名|联系人|聯絡人|敏感|[隐隱]私");
    // The editor can restore an unsent shortcut as plain text, including its numbered option label.
    private static final Pattern UNSAFE_INPUT = Pattern.compile(
            "[@＠/\\\\{}$%*]|\\p{Nd}\\s*·|(?:\\p{Nd}[ .()\\-]*){7}|[a-zA-Z0-9_-]{24}|\\d+\\.\\d+\\.\\d+|(?i)\\b(?:select|where|from)\\b.*[=;]");
    private static final Pattern QUOTED = Pattern.compile("[\"'“‘「]([^\"'”’」\\r\\n]{2,32})[\"'”’」]");
    private static final Pattern CHINESE = Pattern.compile(
            "(?:等于|包含|属于|来自|为|是|[=：:、])\\s*([\\p{IsHan}]{2,12}?)(?=的|和|或|[\\s，。？！、,?!]|$)");
    private static final Pattern ENGLISH = Pattern.compile("(?i)\\b(?:equals|is|called|named|contains)\\s+([a-z]{2,24})(?![a-z0-9_-])");
    private static final Pattern WORD = Pattern.compile(
            "(?<![A-Za-z0-9_./-])([A-Za-z0-9]+(?:[_-][A-Za-z0-9]+)*|[0-9]{1,6}\\.[0-9]{1,4})(?![A-Za-z0-9_/-]|\\.\\d)");
    private static final Pattern TEXT = Pattern.compile("[\\p{IsHan}A-Za-z0-9][\\p{IsHan}A-Za-z0-9 _-]{0,30}[\\p{IsHan}A-Za-z0-9]");
    private static final Pattern DECIMAL = Pattern.compile("[0-9]{1,6}\\.[0-9]{1,4}");
    private static final Set<String> COMMON = Set.of("the", "which", "what", "where", "when", "who", "how", "all",
            "list", "show", "find", "count", "select", "from", "and", "for", "with", "sql", "id", "by", "in", "of", "not", "null");

    private record Term(String text, int start, boolean decimal) {}
    private final List<Term> terms;

    private DatasetSqlLiterals(List<Term> terms) {
        this.terms = terms;
    }

    static DatasetSqlLiterals from(String question) {
        if (question.isBlank() || question.length() > 4000 || SENSITIVE.matcher(question).find()
                || UNSAFE_INPUT.matcher(question).find()) return null;
        var found = new LinkedHashMap<String, Term>();
        var quoted = new BitSet();
        for (var pattern : List.of(QUOTED, CHINESE, ENGLISH, WORD)) {
            var matcher = pattern.matcher(question);
            while (found.size() < 6 && matcher.find()) {
                if (quoted.get(matcher.start(1))) continue;
                if (pattern == QUOTED) quoted.set(matcher.start(), matcher.end());
                String text = matcher.group(1);
                boolean decimal = DECIMAL.matcher(text).matches();
                if (!decimal && (!TEXT.matcher(text).matches() || text.matches("[0-9 -]+")
                        || COMMON.contains(text.toLowerCase(Locale.ROOT)))) continue;
                if (pattern == WORD && !decimal && !text.matches("[A-Z][A-Za-z]+|.*[0-9_-].*")) continue;
                found.putIfAbsent(text, new Term(text, question.codePointCount(0, matcher.start(1)) + 1, decimal));
            }
        }
        return found.isEmpty() ? null : new DatasetSqlLiterals(List.copyOf(found.values()));
    }

    private static boolean accepts(DatasetSqlSample.Column column, Term term) {
        return term.decimal() ? "numeric".equals(column.type()) || "decimal".equals(column.type())
                : column.kind() == DatasetSqlSample.Kind.TEXT;
    }

    DatasetSqlSample projection(DatasetSqlSample sample, JsonNode result, TableEvidence named) {
        String description = named == null ? result.path("description").asText() : named.description();
        String grain = named == null ? result.path("grain").asText() : named.grain();
        if (SENSITIVE.matcher(sample.table()).find() || SENSITIVE.matcher(Objects.toString(description, "")).find()
                || SENSITIVE.matcher(Objects.toString(grain, "")).find()) return null;
        var allowed = new HashSet<String>();
        for (var field : result.path("fields")) {
            String name = field.path("name").asText();
            if (!"id".equalsIgnoreCase(name) && !"name".equalsIgnoreCase(name) && !SENSITIVE.matcher(name).find()
                    && !SENSITIVE.matcher(field.path("comment").asText()).find()
                    && !SENSITIVE.matcher(field.path("description").asText()).find()
                    && !SENSITIVE.matcher(field.path("businessName").asText()).find()) allowed.add(name);
        }
        var columns = sample.columns().stream().filter(c -> allowed.contains(c.name())
                && terms.stream().anyMatch(t -> accepts(c, t))).limit(6).toList();
        return columns.isEmpty() ? null : new DatasetSqlSample(sample.engine(), sample.namespace(), sample.table(), columns);
    }

    // Each aggregate reports one of three states. No candidate is interpolated, even as a pattern.
    String sql(DatasetSqlSample sample) {
        var projection = new StringJoiner(", ");
        var signals = new StringJoiner(", ");
        int index = 0;
        for (var column : sample.columns()) {
            String name = sample.quote(column.name());
            String value = "v" + index++;
            boolean text = column.kind() == DatasetSqlSample.Kind.TEXT;
            String input = text ? "CASE WHEN OCTET_LENGTH(" + name + ") BETWEEN 2 AND 128 THEN " + name + " END" : name;
            projection.add(input + " AS " + value);
            // MySQL-family collations can ignore case, accents or trailing spaces by default.
            String exact = text && !sample.postgres() ? "CAST(" + value + " AS BINARY)" : value;
            String items = "REPLACE(REPLACE(REPLACE(" + exact + ",';',','),'|',','),"
                    + (sample.postgres() ? "CHR(10)" : "CHAR(10)") + ",',')";
            String component = text ? " WHEN POSITION(CONCAT(',', ?, ',') IN CONCAT(',', REPLACE("
                    + items + ",', ',','), ','))>0 THEN 1" : "";
            for (var term : terms) if (accepts(column, term))
                signals.add("CASE WHEN COUNT(*)>=5 THEN MAX(CASE WHEN " + exact + "=? THEN 2"
                        + component + " ELSE 0 END) ELSE 0 END");
        }
        return sample.select() + signals + sample.sampled(projection.toString());
    }

    void bind(DatasetSqlSample sample, PreparedStatement query) throws SQLException {
        int index = 1;
        for (var column : sample.columns()) for (var term : terms) {
            if (!accepts(column, term)) continue;
            if (term.decimal()) query.setBigDecimal(index++, new BigDecimal(term.text()));
            else {
                query.setString(index++, term.text());
                query.setString(index++, term.text());
            }
        }
    }

    String signals(DatasetSqlSample sample, ResultSet row) throws SQLException {
        var matches = JSON.createObjectNode();
        int index = 1;
        for (var column : sample.columns()) for (var term : terms) {
            if (!accepts(column, term)) continue;
            int signal = row.getInt(index++);
            if (signal != 1 && signal != 2) continue;
            var hits = matches.withArray(column.name());
            if (hits.size() < 2) hits.addObject().put("start", term.start()).put("length", term.text().codePointCount(0, term.text().length()))
                    .put("match", signal == 1 ? "item" : "equal");
        }
        return matches.isEmpty() ? null : matches.toString();
    }
}
