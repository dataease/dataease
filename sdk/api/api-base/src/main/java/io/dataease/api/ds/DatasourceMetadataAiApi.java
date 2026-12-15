package io.dataease.api.ds;

import io.dataease.auth.DeApiPath;
import io.dataease.auth.DePermit;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static io.dataease.constant.AuthResourceEnum.DATASOURCE;

@DeApiPath(value = "/datasource/metadata", rt = DATASOURCE)
public interface DatasourceMetadataAiApi {
    @DePermit({"#p0+':manage'"})
    @PostMapping("/{datasourceId}/ai/{kind}")
    Task submit(@PathVariable("datasourceId") Long datasourceId, @PathVariable("kind") Kind kind,
                @RequestBody List<String> tables, @RequestParam(value = "submissionKey", required = false) String submissionKey);

    @DePermit({"#p0+':manage'"})
    @PostMapping("/{datasourceId}/ai/{kind}/status")
    Task status(@PathVariable("datasourceId") Long datasourceId, @PathVariable("kind") Kind kind,
                @RequestBody StatusRequest request);

    record StatusRequest(String taskId, String submissionKey, List<String> tables, boolean includeLatest) {}

    enum Kind { RELATION, SEMANTIC }
    enum Status { QUEUED, RUNNING, SUCCESS, PARTIAL, FAILED, CANCELLED }
    record Task(String id, Status status, int written, int skipped, int failed, String errorCode, String errorMessage,
                String stackTrace, boolean owned, String diagnosticId, Long refreshAt) {}
}
