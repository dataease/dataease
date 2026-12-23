package io.dataease.exportCenter.server;

import io.dataease.constant.AuthConstant;
import io.dataease.exportCenter.manage.ExportCenterDownLoadManage;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;

@Hidden
@RestController
public class SpreadsheetExportQueryServer {
    @Resource
    private ExportCenterDownLoadManage exportManage;

    @PostMapping(value = AuthConstant.SPREADSHEET_EXPORT_QUERY_PATH, consumes = "application/json")
    public Object query(@RequestHeader(value = "X-DE-Spreadsheet-Export-Ticket", required = false) String ticket,
                        InputStream body) throws IOException {
        return exportManage.querySpreadsheetTask(ticket, body);
    }
}
