package io.dataease.job.schedule;

import io.dataease.commons.utils.CronUtils;
import io.dataease.license.config.XpackInteract;
import jakarta.annotation.Resource;
import org.quartz.CronScheduleBuilder;
import org.quartz.CronTrigger;
import org.quartz.JobBuilder;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component("deXpackDataSyncTaskExecutor")
public class DeXpackDataSyncTaskExecutor {

    private static final String SYNC_JOB_GROUP = "SYNC_TASK";
    private static final String SYNC_SIMPLE_JOB_GROUP = "SYNC_SIMPLE_TASK";

    @Resource
    private ScheduleManager scheduleManager;

    @Resource
    private Scheduler scheduler;

    @XpackInteract(value = "dataSyncTaskExecutor", replace = true)
    public boolean execute(Map<String, Object> taskData) {
        return false;
    }

    @XpackInteract(value = "dataSyncTaskExecutor", replace = true)
    public void init() {
    }

    /**
     * 添加或更新定时任务
     *
     * @param taskId    任务ID
     * @param cron      cron表达式
     * @param startTime 开始时间
     * @param endTime   结束时间
     * @param jobData   任务数据
     */
    public void addOrUpdateSyncTask(String taskId, String cron, Long startTime, Long endTime, Map<String, Object> jobData) {
        scheduleSyncCron(taskId, cron, startTime, endTime, jobData);
    }

    /**
     * 按注册时的生效窗口确定首个触发点，返回实际注册时间，无后续触发时返回 -1
     */
    public long scheduleSyncCron(String taskId, String cron, Long startTime, Long endTime, Map<String, Object> jobData) {
        List<Long> times = CronUtils.getNextTriggerTimes(cron, startTime, endTime, 1);
        if (times.isEmpty()) {
            removeSyncTask(taskId, false);
            return -1L;
        }
        JobKey jobKey = new JobKey(taskId, SYNC_JOB_GROUP);
        TriggerKey triggerKey = new TriggerKey(taskId, SYNC_JOB_GROUP);

        // 准备JobDataMap
        JobDataMap jobDataMap = jobData != null ? new JobDataMap(jobData) : new JobDataMap();
        jobDataMap.put("taskId", taskId);
        // 调度任务
        jobDataMap.put("startTime", startTime);
        jobDataMap.put("endTime", endTime);
        jobDataMap.put("executeOnce", Boolean.FALSE);
        JobDetail job = JobBuilder.newJob(DeXpackDataSyncTaskScheduleJob.class)
                .withIdentity(jobKey).usingJobData(jobDataMap).build();
        // 使用同一触发点构建并替换任务，避免再次推算时跨过截止时间
        CronTrigger trigger = TriggerBuilder.newTrigger().withIdentity(triggerKey).forJob(job)
                .startAt(new Date(times.getFirst()))
                .endAt(endTime != null && endTime > 0 ? new Date(endTime) : null)
                .withSchedule(CronScheduleBuilder.cronSchedule(cron)).build();
        try {
            scheduler.scheduleJob(job, Set.of(trigger), true);
            return times.getFirst();
        } catch (SchedulerException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 添加或更新简单轮询任务
     *
     * @param taskId  任务ID
     * @param period  间隔时间，5m 5h
     * @param jobData 任务数据
     */
    public void addOrUpdateSyncSimpleJob(String taskId, String period, Long startTime, Long endTime, Map<String, Object> jobData) {
        JobKey jobKey = new JobKey(taskId, SYNC_SIMPLE_JOB_GROUP);
        TriggerKey triggerKey = new TriggerKey(taskId, SYNC_SIMPLE_JOB_GROUP);
        // 准备JobDataMap
        JobDataMap jobDataMap = jobData != null ? new JobDataMap(jobData) : new JobDataMap();
        jobDataMap.put("taskId", taskId);
        jobDataMap.put("executeOnce", Boolean.FALSE);
        try {
            scheduleManager.addOrUpdateSimpleJobForCustomTime(jobKey, triggerKey, DeXpackDataSyncTaskScheduleJob.class, new Date(startTime), endTime != null ? new Date(endTime) : null, period, jobDataMap);
        } catch (SchedulerException e) {
            throw new RuntimeException(e);
        }

    }

    public void removeSyncTask(String taskId, boolean isSimpleJob) {
        String jobGroup = isSimpleJob ? SYNC_SIMPLE_JOB_GROUP : SYNC_JOB_GROUP;
        JobKey jobKey = new JobKey(taskId, jobGroup);
        TriggerKey triggerKey = new TriggerKey(taskId, jobGroup);
        if (scheduleManager.exist(jobKey)) {
            scheduleManager.removeJob(jobKey, triggerKey);
        }
    }

    /**
     * 获取间隔任务的下一次执行时间
     */
    public Long getSimpleJobNextFireTime(String taskId, Date currentTime) {
        TriggerKey triggerKey = new TriggerKey(taskId, SYNC_SIMPLE_JOB_GROUP);
        return scheduleManager.getNextSimpleTriggerTime(triggerKey, currentTime);
    }

    public void pauseTrigger(String taskId, boolean isSimpleJob) {
        String jobGroup = isSimpleJob ? SYNC_SIMPLE_JOB_GROUP : SYNC_JOB_GROUP;
        TriggerKey triggerKey = new TriggerKey(taskId, jobGroup);
        scheduleManager.pauseTrigger(triggerKey);
    }

    public void resumeTrigger(String taskId, boolean isSimpleJob) {
        String jobGroup = isSimpleJob ? SYNC_SIMPLE_JOB_GROUP : SYNC_JOB_GROUP;
        TriggerKey triggerKey = new TriggerKey(taskId, jobGroup);
        scheduleManager.resumeTrigger(triggerKey);
    }
}
