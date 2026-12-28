package io.dataease.dataset.manage;

import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.dataset.union.UnionDTO;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.i18n.Translator;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Physical identifiers must come from the metadata of their owning table. */
final class DatasetOriginNameValidation {
    private DatasetOriginNameValidation() {
    }

    @FunctionalInterface
    interface MetadataValidator {
        void validate(DatasetTableDTO table, List<DatasetTableFieldDTO> fields) throws Exception;
    }

    static boolean isPhysicalField(DatasetTableFieldDTO field) {
        return field.getExtField() == null
                || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_NORMAL)
                || Objects.equals(field.getExtField(), ExtFieldConstant.EXT_COPY);
    }

    private static void reject() {
        DEException.throwException(Translator.get("i18n_sql_invalid"));
    }

    static void validateNames(List<DatasetTableFieldDTO> fields, List<String> metadataNames) {
        for (DatasetTableFieldDTO field : fields) {
            if (isPhysicalField(field) && (StringUtils.isBlank(field.getOriginName())
                    || metadataNames == null || !metadataNames.contains(field.getOriginName()))) {
                reject();
            }
        }
    }

    private static void collectTables(List<UnionDTO> nodes, Map<Long, DatasetTableDTO> tables) {
        if (nodes == null) return;
        for (UnionDTO node : nodes) {
            if (node == null) reject();
            DatasetTableDTO table = node.getCurrentDs();
            if (table == null || table.getId() == null || tables.putIfAbsent(table.getId(), table) != null) reject();
            collectTables(node.getChildrenDs(), tables);
        }
    }

    static void validateAllFields(DatasetGroupInfoDTO dataset, MetadataValidator validator) throws Exception {
        Map<Long, DatasetTableDTO> tables = new LinkedHashMap<>();
        collectTables(dataset.getUnion(), tables);
        Map<Long, List<DatasetTableFieldDTO>> fieldsByTable = new LinkedHashMap<>();
        if (dataset.getAllFields() == null) return;
        for (DatasetTableFieldDTO field : dataset.getAllFields()) {
            if (field == null) reject();
            if (!isPhysicalField(field)) continue;
            if (!tables.containsKey(field.getDatasetTableId())) reject();
            fieldsByTable.computeIfAbsent(field.getDatasetTableId(), key -> new ArrayList<>()).add(field);
        }
        for (Map.Entry<Long, List<DatasetTableFieldDTO>> entry : fieldsByTable.entrySet()) {
            validator.validate(tables.get(entry.getKey()), entry.getValue());
        }
    }
}
