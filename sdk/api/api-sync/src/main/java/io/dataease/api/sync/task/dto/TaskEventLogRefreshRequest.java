package io.dataease.api.sync.task.dto;

import java.util.List;

/**
 * 当前页仍需刷新的日志，两个来源的 ID 可能相同
 */
public record TaskEventLogRefreshRequest(String taskId, List<String> syncIds, List<String> fieldChangeIds) {
}
