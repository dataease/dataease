package io.dataease.engine.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class SqlExpressionGuardTest {
    @Test
    public void stripsEachTimeUnitAndKeepsTheClosingParentheses() {
        String sql = "SELECT FLOOR(CEIL(ts TO DAY) to MoNtH), FLOOR(other TO YEAR) FROM events";
        assertEquals("SELECT FLOOR(CEIL(ts)), FLOOR(other) FROM events", SqlExpressionGuard.forScopeParser(sql));
    }

    @Test
    public void acceptsAsciiWhitespaceAndUnderscores() {
        assertEquals("FLOOR(?)", SqlExpressionGuard.forScopeParser("FLOOR(? \t\ntO\r\fSQL_TSI_DAY\u000B)"));
    }

    @Test
    public void leavesIncompleteOrNonMatchingSuffixesUntouched() {
        for (String sql : new String[]{"", ")", "TO DAY)", "FLOOR(tsTO DAY)", "FLOOR(ts TODAY)",
                "FLOOR(ts TO )", "FLOOR(ts TO DAY2)", "FLOOR(ts TO DAY, x)", "FLOOR(ts TO DAY",
                "FLOOR(ts\u2003TO DAY)", "FLOOR(ts TO 月)", "EXTRACT(MONTH FROM ts)"}) {
            assertSame(sql, SqlExpressionGuard.forScopeParser(sql));
        }
    }
}
