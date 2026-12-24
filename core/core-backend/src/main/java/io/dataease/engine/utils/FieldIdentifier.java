package io.dataease.engine.utils;

import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;

import java.util.regex.Pattern;

/** Validation at both persistence and SQL rendering boundaries, including historical fields. */
public final class FieldIdentifier {
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_]{1,64}");
    // 单引号是被引用列名的合法字符；仍拒绝标识符定界符和控制字符。
    private static final Pattern ILLEGAL = Pattern.compile("[\\p{Cntrl}\"`\\[\\];\\\\]");

    private FieldIdentifier() {
    }

    public static String alias(String value) {
        if (value == null || !ALIAS.matcher(value).matches()) {
            DEException.throwException("Illegal dataset field alias");
        }
        return value;
    }

    public static String physical(String value) {
        if (value == null || value.isBlank() || ILLEGAL.matcher(value).find()) {
            DEException.throwException("Illegal dataset column identifier");
        }
        return value;
    }

    public static void validate(DatasetTableFieldDTO field) {
        if (field.getDataeaseName() != null && !field.getDataeaseName().isEmpty()) alias(field.getDataeaseName());
        if (field.getFieldShortName() != null && !field.getFieldShortName().isEmpty()) alias(field.getFieldShortName());
        if (Integer.valueOf(0).equals(field.getExtField())) physical(field.getOriginName());
    }
}
