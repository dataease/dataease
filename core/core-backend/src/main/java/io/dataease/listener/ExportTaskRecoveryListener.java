package io.dataease.listener;

import io.dataease.exportCenter.manage.ExportCenterManage;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 启动和定时巡检使用同一套实例判活和轮次校验。 */
@Component
@Order(value = 2)
public class ExportTaskRecoveryListener implements ApplicationListener<ApplicationReadyEvent> {

    @Resource
    private ExportCenterManage exportCenterManage;

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        try {
            exportCenterManage.recoverOrphanExportTasks();
        } catch (RuntimeException ex) {
            // 启动时元数据库暂不可用，保留记录交给定时巡检重试。
            LogUtil.error(ex);
        }
    }
}
