package io.dataease.api.sync.task.api;

import io.dataease.result.PageResult;
import io.dataease.api.sync.task.dto.TaskLogGridRequest;
import io.dataease.api.sync.task.dto.TaskEventLogGridRequest;
import io.dataease.api.sync.task.dto.TaskEventLogRefreshRequest;
import io.dataease.api.sync.task.dto.TaskLogType;
import io.dataease.api.sync.task.vo.TaskEventLogVO;
import io.dataease.api.sync.task.vo.TaskFieldChangeLogVO;
import io.dataease.api.sync.task.vo.LogResultVO;
import io.dataease.api.sync.task.vo.TaskLogVO;
import io.dataease.api.sync.task.vo.TaskLogClearResultVO;
import io.dataease.auth.DeApiPath;
import io.dataease.auth.DePermit;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

import static io.dataease.constant.AuthResourceEnum.TASK;

/**
 * @author fit2cloud
 * @date 2023/12/4 12:43
 **/
@Hidden
@DeApiPath(value = "/sync/task/log", rt = TASK)
public interface TaskLogApi {
    @PostMapping("/events/pager/{goPage}/{pageSize}")
    @DePermit("m:read")
    PageResult<TaskEventLogVO> eventPager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize,
                                        @RequestBody TaskEventLogGridRequest request);

    @PostMapping("/events/refresh")
    @DePermit("m:read")
    List<TaskEventLogVO> refreshEvents(@RequestBody TaskEventLogRefreshRequest request);

    @GetMapping("/changes/{logId}")
    @DePermit("m:read")
    TaskFieldChangeLogVO fieldChangeDetail(@PathVariable("logId") String logId);

    @PostMapping("/events/delete/{taskType}/{logId}")
    @DePermit("m:read")
    void deleteEvent(@PathVariable("taskType") TaskLogType taskType, @PathVariable("logId") String logId);

    @PostMapping("/events/clear")
    @DePermit("m:read")
    TaskLogClearResultVO clearEventLogs(@RequestBody TaskLogVO request);

    @PostMapping("/pager/{goPage}/{pageSize}")
    @DePermit("m:read")
    PageResult<TaskLogVO> pager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @RequestBody TaskLogGridRequest request);

    @GetMapping("/detail/{logId}/{fromLineNum}")
    @DePermit("m:read")
    LogResultVO logDetail(@PathVariable("logId") String logId, @PathVariable("fromLineNum") int fromLineNum);

    @GetMapping("/connection/{logId}")
    @DePermit("m:read")
    void checkLogConnection(@PathVariable("logId") String logId);

    @PostMapping("/save")
    @DePermit("m:read")
    void saveLog(@RequestBody TaskLogVO logDetail);

    @PostMapping("/update")
    @DePermit("m:read")
    void updateLog(@RequestBody TaskLogVO logDetail);

    @PostMapping("/deleteByJobId/{jobId}")
    @DePermit("m:read")
    void deleteByJobId(@PathVariable("jobId") String jobId);

    @PostMapping("/delete/{logId}")
    @DePermit("m:read")
    void deleteById(@PathVariable("logId") String logId);

    @PostMapping("/clear")
    @DePermit("m:read")
    TaskLogClearResultVO clearJobLog(@RequestBody TaskLogVO taskLogVO);

    @GetMapping("/clear/result")
    @DePermit("m:read")
    TaskLogClearResultVO clearResult();

    @PostMapping("terminationTask/{logId}")
    @DePermit("m:read")
    void terminationTask(@PathVariable("logId") String logId);

    @PostMapping("/getLogResourceId")
    @DePermit("m:read")
    Long getLogResourceId(@RequestBody Map<String, String> params);

    @PostMapping("/query2Root")
    @DePermit("m:read")
    String query2Root(@RequestBody Map<String, String> params);

}
