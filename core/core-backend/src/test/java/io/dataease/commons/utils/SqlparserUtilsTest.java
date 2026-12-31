package io.dataease.commons.utils;

import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.visualization.manage.ResourcePermissionManage;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.dataease.commons.utils.SqlparserUtils.replaceQuotedIdentifiers;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SqlparserUtilsTest {
    @Test
    public void convertsOnlyBacktickIdentifiersAndEscapesTheTargetQuote() {
        String protectedText = "'a''`x`$1', \"a\"\"`x`\", ";
        String sql = "SELECT " + protectedText + "`a``b`, `a\"b`, `c]d`, `$1`";
        assertEquals("SELECT " + protectedText + "\"a`b\", \"a\"\"b\", \"c]d\", \"$1\"",
                replaceQuotedIdentifiers(sql, "\"", "\""));
        assertEquals("SELECT " + protectedText + "[a`b], [a\"b], [c]]d], [$1]",
                replaceQuotedIdentifiers(sql, "[", "]"));
        assertSame(sql, replaceQuotedIdentifiers(sql, "`", "`"));
        assertEquals("SELECT id", replaceQuotedIdentifiers("SELECT `id`", "", ""));
    }

    @Test
    public void respectsBracketQuotingOnlyInBracketDialects() {
        String sql = "SELECT [a]]`b`], `c`";
        assertEquals("SELECT [a]]`b`], [c]", replaceQuotedIdentifiers(sql, "[", "]"));
        assertEquals("SELECT items[\"idx\"]", replaceQuotedIdentifiers("SELECT items[`idx`]", "\"", "\""));
    }

    @Test
    public void preservesDollarQuotedLiteralsAndChecksTokenBoundaries() {
        String literals = "$$a`b`$$, $标签_1$line\n$other$`c`$标签_1$, ";
        assertEquals(literals + "\"id\"", replaceQuotedIdentifiers(literals + "`id`", "\"", "\""));
        assertEquals("a$$, \"id\", b$$", replaceQuotedIdentifiers("a$$, `id`, b$$", "\"", "\""));
        assertEquals("$1$, \"id\", $1$", replaceQuotedIdentifiers("$1$, `id`, $1$", "\"", "\""));
    }

    @Test
    public void preservesIncompleteTokensAndStillConvertsCompleteIdentifiers() {
        assertEquals("SELECT \"a\", `unfinished", replaceQuotedIdentifiers("SELECT `a`, `unfinished", "\"", "\""));
        assertEquals("$tag$ \"a\"", replaceQuotedIdentifiers("$tag$ `a`", "\"", "\""));
        assertEquals("items[[a]", replaceQuotedIdentifiers("items[`a`", "[", "]"));
        String prefix = "$first$ $second$ $body$`literal`$body$ ";
        assertEquals(prefix + "\"id\"", replaceQuotedIdentifiers(prefix + "`id`", "\"", "\""));
    }

    @Test
    public void preservesBindingsAndLiteralsForBothParameterSyntaxes() {
        DatasourceSchemaDTO source = new DatasourceSchemaDTO();
        source.setType("pg");
        String details = """
                [{"variableName":"id","deType":2,"operator":"eq","defaultValue":"42"}]
                """;
        for (String predicate : List.of("id = ${id}", "$DE_PARAM{id = $[id]}")) {
            String sql = "SELECT `id`, 'a''`x`$1' FROM orders WHERE " + predicate;
            var result = new SqlparserUtils().handleVariableDefaultValueWithPreparedParams(
                    sql, details, true, true, null, false, Map.of(1L, source), null, null);
            assertEquals("SELECT \"id\", 'a''`x`$1' FROM orders WHERE id = ?", result.getSql());
            assertEquals(1, result.getTableFieldWithValues().size());
            assertEquals("42", result.getTableFieldWithValues().getFirst().getValue().toString());
        }
    }

    @Test
    public void limitsSystemVariableTokenContentToThirtyCharacters() {
        String content30 = "$f2cde[" + "a".repeat(30) + "]";
        String content31 = "$f2cde[" + "a".repeat(31) + "]";
        for (String regex : List.of(
                SqlparserUtils.regex2,
                DeSqlparserUtils.sysVariableRegex,
                ResourcePermissionManage.regex2)) {
            Matcher matcher = Pattern.compile(regex).matcher(content30);
            assertTrue(matcher.find());
            assertEquals("a".repeat(30), matcher.group(1));
            assertFalse(Pattern.compile(regex).matcher(content31).find());
        }
    }

    @Test
    public void parsesStandardVariablesWithLineTerminatorSemantics() {
        assertEquals(List.of("a"), SqlparserUtils.findVariableNames("${a}"));
        assertEquals(List.of("a", "b"), SqlparserUtils.findVariableNames("${a}${b}"));
        assertEquals(List.of("a"), SqlparserUtils.findVariableNames("prefix${a}suffix"));
        assertEquals(List.of(""), SqlparserUtils.findVariableNames("${}"));
        assertEquals(List.of("a${b"), SqlparserUtils.findVariableNames("${a${b}}"));
        assertEquals(List.of("b"), SqlparserUtils.findVariableNames("${a\n${b}}"));
        assertTrue(SqlparserUtils.findVariableNames("${a\nb}").isEmpty());
        assertTrue(SqlparserUtils.findVariableNames("${a\u2028b}").isEmpty());
        assertTrue(SqlparserUtils.findVariableNames("${a\r\nb}").isEmpty());
        assertTrue(SqlparserUtils.findVariableNames("${a".repeat(100_000)).isEmpty());
    }

    @Test
    public void parsesDeParameterSegmentsWithLineTerminatorSemantics() {
        assertEquals(List.of("id = $[id]", "name = 'a'"),
                SqlparserUtils.findBraceSegments("$DE_PARAM{id = $[id]}$DE_PARAM{name = 'a'}", SqlparserUtils.DE_PARAM_OPEN)
                        .stream().map(SqlparserUtils.DelimitedSegment::content).toList());
        assertEquals(List.of("b"),
                SqlparserUtils.findBraceSegments("$DE_PARAM{a\n$DE_PARAM{b}}", SqlparserUtils.DE_PARAM_OPEN)
                        .stream().map(SqlparserUtils.DelimitedSegment::content).toList());
        assertTrue(SqlparserUtils.findBraceSegments("$DE_PARAM{a".repeat(100_000), SqlparserUtils.DE_PARAM_OPEN).isEmpty());
    }

    @Test
    public void resolvesStandardVariablesInsideQuotedLiterals() {
        DatasourceSchemaDTO source = new DatasourceSchemaDTO();
        source.setType("pg");
        String details = """
                [{"variableName":"id","deType":2,"operator":"eq","defaultValue":"42"}]
                """;
        for (String[] testCase : List.of(
                new String[]{"SELECT 'prefix-${id}-suffix'", "prefix-42-suffix"},
                new String[]{"SELECT '${id}'", "42"})) {
            var result = new SqlparserUtils().handleVariableDefaultValueWithPreparedParams(
                    testCase[0], details, true, true, null, false, Map.of(1L, source), null, null);
            assertEquals("SELECT ?", result.getSql());
            assertEquals(1, result.getTableFieldWithValues().size());
            assertEquals("id", result.getTableFieldWithValues().getFirst().getFiledName());
            assertEquals(testCase[1], result.getTableFieldWithValues().getFirst().getValue().toString());
        }
    }
}
