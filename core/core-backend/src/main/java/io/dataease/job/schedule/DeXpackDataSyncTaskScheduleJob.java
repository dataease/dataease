package io.dataease.job.schedule;

import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.utils.LogUtil;
import org.quartz.CronTrigger;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.stereotype.Component;

@Component
public class DeXpackDataSyncTaskScheduleJob implements Job {

    @Override
    public void execute(JobExecutionContext jobExecutionContext) throws JobExecutionException {
        JobDataMap jobDataMap = jobExecutionContext.getJobDetail().getJobDataMap();
        DeXpackDataSyncTaskExecutor deTaskExecutor = CommonBeanFactory.getBean(DeXpackDataSyncTaskExecutor.class);
        assert deTaskExecutor != null;
        try {
            LicenseUtil.validate();
            if (jobExecutionContext.getTrigger() instanceof CronTrigger) {
                // 计划时间只属于本次触发，不能写回持久化的 JobDetail
                jobDataMap = new JobDataMap(jobDataMap);
                jobDataMap.put("scheduledFireTime", jobExecutionContext.getScheduledFireTime().getTime());
            }
            deTaskExecutor.execute(jobDataMap);
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e.getCause());
        }
    }
}
