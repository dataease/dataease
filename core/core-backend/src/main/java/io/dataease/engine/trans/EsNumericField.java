package io.dataease.engine.trans;

import io.dataease.constant.DeTypeConstants;
import io.dataease.constant.SQLConstants;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;

final class EsNumericField {
    private EsNumericField() {
    }

    static boolean applies(DatasetTableFieldDTO field, boolean isCross, String dsType) {
        return !isCross && "es".equalsIgnoreCase(dsType)
                && !Objects.equals(field.getDeExtractType(), DeTypeConstants.DE_TIME)
                && (Objects.equals(field.getDeType(), DeTypeConstants.DE_INT) || Objects.equals(field.getDeType(), DeTypeConstants.DE_FLOAT));
    }

    static String expression(DatasetTableFieldDTO field, String originField) {
        // ES has no fixed-point DECIMAL. Preserve mapping-native values, including unsigned_long.
        if (isPhysical(field) && Objects.equals(field.getDeType(), field.getDeExtractType())) {
            return originField;
        }
        String type = Objects.equals(field.getDeType(), DeTypeConstants.DE_INT) ? "BIGINT" : "DOUBLE";
        return String.format(SQLConstants.CAST, originField, type);
    }

    static boolean hasExactIntegerMapping(DatasetTableFieldDTO field) {
        return Objects.equals(field.getExtField(), ExtFieldConstant.EXT_NORMAL) && Objects.equals(field.getDeExtractType(), DeTypeConstants.DE_INT)
                && StringUtils.equalsAnyIgnoreCase(field.getType(), "byte", "short", "integer", "long", "unsigned_long");
    }

    private static boolean isPhysical(DatasetTableFieldDTO field) {
        return field.getExtField() == null || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_NORMAL)
                || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_COPY);
    }
}
