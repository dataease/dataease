package io.dataease.api.export;

import io.swagger.v3.oas.annotations.Hidden;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;

import java.util.HashMap;

@Hidden
public interface BaseExportApi {

    String addSpreadsheetTask(Long resourceId, String resourceName, SpreadsheetExportRequest request);

    void addTask(String exportFromId, String exportFromType, HashMap<String, Object> request, Long userId, Long org);


}
