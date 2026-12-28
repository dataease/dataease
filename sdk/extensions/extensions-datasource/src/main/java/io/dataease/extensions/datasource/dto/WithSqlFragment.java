package io.dataease.extensions.datasource.dto;

public final class WithSqlFragment {
    private WithSqlFragment() {
    }

    // Preserve the greedy match by tracking the earliest WITH and latest valid ) SELECT.
    public static String find(String sql) {
        int start = -1;
        int opening = -1;
        int end = -1;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (start < 0) {
                if (sql.regionMatches(true, i, "WITH", 0, 4)) {
                    if (i == 0) {
                        return null;
                    }
                    start = i;
                }
            } else if (opening < 0 && i > start + 4 && (ch == 'a' || ch == 'A')) {
                int next = i + 1;
                if (sql.regionMatches(true, next, "S", 0, 1)) {
                    next++;
                }
                next = skipWhitespace(sql, next);
                if (next < sql.length() && sql.charAt(next) == '(') {
                    opening = next;
                }
            } else if (opening >= 0 && i > opening + 1 && ch == ')') {
                int next = skipWhitespace(sql, i + 1);
                if (sql.regionMatches(true, next, "SELECT", 0, 6)) {
                    end = next;
                }
            }
        }
        return end < 0 ? null : sql.substring(start, end);
    }

    private static int skipWhitespace(String sql, int index) {
        while (index < sql.length() && " \t\n\r\f\013".indexOf(sql.charAt(index)) >= 0) {
            index++;
        }
        return index;
    }
}
