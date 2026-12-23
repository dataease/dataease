package io.dataease.exportCenter.manage;

import io.dataease.utils.LogUtil;
import org.springframework.stereotype.Component;

import java.net.InetAddress;

/**
 * 导出任务的节点身份。
 * Quartz 实例名为 AUTO 生成的 hostname+timestamp；
 * 这里使用本机 hostname 作为稳定节点标识，避免每次重启的 hostname+timestamp 变化。
 * 恢复逻辑会把 hostname 与 QRTZ_SCHEDULER_STATE 中 AUTO 生成的 hostname+timestamp 实例名
 * 做匹配，判断节点是否存活。
 */
@Component
public class ExportNodeIdentity {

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
