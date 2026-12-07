package io.dataease.ai.scene.sql;

import java.util.regex.Pattern;

final class DatasetSqlAuthorIntent {
    private DatasetSqlAuthorIntent() { }

    static boolean mentions(String request, String name) {
        return mentions(request, name, true);
    }

    static boolean mentions(String request, String name, boolean ignoreCase) {
        if (request == null || name == null || name.isBlank() || name.length() > 1024) return false;
        int flags = ignoreCase ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
        return Pattern.compile("(?<![A-Za-z0-9_$])" + Pattern.quote(name) + "(?![A-Za-z0-9_$])", flags)
                .matcher(request).find();
    }
}
