package io.dataease.engine.trans;

import io.dataease.api.chart.dto.DeSortField;
import io.dataease.constant.SQLConstants;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.model.SQLObj;
import org.apache.commons.lang3.ObjectUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * @Author Junjun
 */
public class DatasetOrder2SQLObj {

    public static void getOrders(SQLMeta meta, List<DeSortField> sortFields, List<DatasetTableFieldDTO> originFields) {
        SQLObj tableObj = meta.getTable();
        List<SQLObj> xOrders = meta.getXOrders() == null ? new ArrayList<>() : meta.getXOrders();
        if (ObjectUtils.isEmpty(tableObj)) {
            return;
        }
        if (ObjectUtils.isNotEmpty(sortFields)) {
            for (DeSortField sort : sortFields) {
                String direction = Order2SQLObj.orderDirection(sort);
                int index = Utils.requireDatasetFieldIndex(sort.getId(), originFields);
                String fieldAlias = String.format(SQLConstants.FIELD_ALIAS_X_PREFIX, index);
                SQLObj order = SQLObj.builder()
                        .orderField(String.format(SQLConstants.FIELD_DOT, fieldAlias))
                        .orderAlias(String.format(SQLConstants.FIELD_DOT, fieldAlias))
                        .orderDirection(direction).build();
                xOrders.add(order);
            }
            meta.setXOrders(xOrders);
        }
    }

}
