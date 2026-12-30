package io.dataease.exportCenter.manage;

import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.net.InetAddress;

@Component
public class ExportNodeIdentity {

    @Lazy
    @Resource
    private Scheduler scheduler;

    /** 导出任务归属到进程，避免同名节点或重启后误认旧任务。 */
    public String exportInstanceId() {
        try {
            return scheduler.getSchedulerInstanceId();
        } catch (SchedulerException e) {
            throw new IllegalStateException("Cannot determine export scheduler instance", e);
        }
    }

    public String schedulerName() {
        try {
            return scheduler.getSchedulerName();
        } catch (SchedulerException e) {
            throw new IllegalStateException("Cannot determine export scheduler name", e);
        }
    }

    // 数据源同步等既有调用仍需稳定的主机名。
    public String currentInstanceId() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            LogUtil.warn("Failed to resolve local hostname for export node identity", e);
            return "unknown";
        }
    }

    /**
     * 规范化 Quartz 实例名：AUTO 生成的 hostname + 13 位时间戳 只保留 hostname。
     * 用于把任务记录的 qrtzInstance 与
     * QRTZ_SCHEDULER_STATE.INSTANCE_NAME 对齐比较。
     */
    public static String normalizeQuartzInstanceName(String instanceName) {
        if (instanceName == null) {
            return null;
        }
        if (instanceName.length() > 13) {
            String suffix = instanceName.substring(instanceName.length() - 13);
            if (suffix.chars().allMatch(Character::isDigit)) {
                return instanceName.substring(0, instanceName.length() - 13);
            }
        }
        return instanceName;
    }
}
