package io.dataease.job.schedule;


import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.quartz.*;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ScheduleManager {

    @Resource
    private Scheduler scheduler;

    /**
     * 添加 simpleJob
     *
     * @param jobKey
     * @param triggerKey
     * @param cls
     * @param repeatIntervalTime
     * @param jobDataMap
     * @throws SchedulerException
     */
    public void addSimpleJob(JobKey jobKey, TriggerKey triggerKey, Class<? extends Job> cls, int repeatIntervalTime,
                             JobDataMap jobDataMap) throws SchedulerException {

        JobBuilder jobBuilder = JobBuilder.newJob(cls).withIdentity(jobKey);

        if (jobDataMap != null) {
            jobBuilder.usingJobData(jobDataMap);
        }

        JobDetail jd = jobBuilder.build();

        SimpleTrigger trigger = TriggerBuilder.newTrigger().withIdentity(triggerKey)
                .withSchedule(
                        SimpleScheduleBuilder.simpleSchedule().withIntervalInHours(repeatIntervalTime).repeatForever())
                .startNow().build();

        scheduler.scheduleJob(jd, trigger);
    }

    public void addSimpleJob(JobKey jobKey, TriggerKey triggerKey, Class<? extends Job> cls, int repeatIntervalTime)
            throws SchedulerException {
        addSimpleJob(jobKey, triggerKey, cls, repeatIntervalTime);
    }

    /**
     * 添加 cronJob
     *
     * @param jobKey
     * @param triggerKey
     * @param jobClass
     * @param cron
     * @param jobDataMap
     */
    public void addCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                           Date endTime, JobDataMap jobDataMap) {
        addCronJob(jobKey, triggerKey, jobClass, cron, startTime, endTime, jobDataMap, new JobDataMap());
    }

    private void addCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                            Date endTime, JobDataMap jobDataMap, JobDataMap triggerData) {
        try {

            LogUtil.info("addCronJob: " + triggerKey.getName() + "," + triggerKey.getGroup());

            JobBuilder jobBuilder = JobBuilder.newJob(jobClass).withIdentity(jobKey);
            if (jobDataMap != null) {
                jobBuilder.usingJobData(jobDataMap);
            }
            JobDetail jobDetail = jobBuilder.build();

            TriggerBuilder<Trigger> triggerBuilder = TriggerBuilder.newTrigger();

            triggerBuilder.withIdentity(triggerKey);
            triggerBuilder.usingJobData(triggerData);

            Date effectiveStart = startTime == null || startTime.getTime() <= 0 ? new Date() : startTime;
            Date nTimeByCron = getNTimeByCron(cron, effectiveStart);
            if (nTimeByCron == null) {
                DEException.throwException(Translator.get("i18n_cron_no_future_fire"));
            }
            triggerBuilder.startAt(nTimeByCron);

            if (endTime != null) {
                if (endTime.before(nTimeByCron)) {
                    triggerBuilder.endAt(nTimeByCron);
                } else {
                    triggerBuilder.endAt(endTime);
                }
            } else {
                triggerBuilder.endAt(null);
            }

            triggerBuilder.withSchedule(CronScheduleBuilder.cronSchedule(cron));

            CronTrigger trigger = (CronTrigger) triggerBuilder.build();

            scheduler.scheduleJob(jobDetail, trigger);

        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public void addCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                           Date endTime) {
        addCronJob(jobKey, triggerKey, jobClass, cron, startTime, endTime, null);
    }

    public void addSingleJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, Date date, JobDataMap jobDataMap) {
        addSingleJob(jobKey, triggerKey, jobClass, date, jobDataMap, new JobDataMap());
    }

    private void addSingleJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, Date date, JobDataMap jobDataMap,
                              JobDataMap triggerData) {
        try {
            LogUtil.info("addSingleJob: " + triggerKey.getName() + "," + triggerKey.getGroup());

            JobBuilder jobBuilder = JobBuilder.newJob(jobClass).withIdentity(jobKey);
            if (jobDataMap != null) {
                jobBuilder.usingJobData(jobDataMap);
            }
            JobDetail jobDetail = jobBuilder.build();

            TriggerBuilder<Trigger> triggerBuilder = TriggerBuilder.newTrigger();

            triggerBuilder.withIdentity(triggerKey);
            triggerBuilder.usingJobData(triggerData);

            if (date != null && date.after(new Date())) {
                triggerBuilder.startAt(date);
            } else {
                triggerBuilder.startNow();
            }
            Trigger trigger = triggerBuilder.build();

            scheduler.scheduleJob(jobDetail, trigger);

        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public void addSingleJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, Date date) {
        addSingleJob(jobKey, triggerKey, jobClass, date, null);
    }

    /**
     * 修改 cronTrigger
     *
     * @param triggerKey
     * @param cron
     * @throws SchedulerException
     */
    public void modifyCronJobTime(TriggerKey triggerKey, String cron, Date startTime, Date endTime)
            throws SchedulerException {
        modifyCronJobTime(triggerKey, cron, startTime, endTime, new JobDataMap());
    }

    private void modifyCronJobTime(TriggerKey triggerKey, String cron, Date startTime, Date endTime,
                                   JobDataMap triggerData) throws SchedulerException {
        LogUtil.info("modifyCronJobTime: " + triggerKey.getName() + "," + triggerKey.getGroup());

        try {
            Trigger existing = scheduler.getTrigger(triggerKey);

            if (existing == null) {
                return;
            }

            /** 方式一 ：调用 rescheduleJob 开始 */
            TriggerBuilder<Trigger> triggerBuilder = TriggerBuilder.newTrigger();// 触发器

            triggerBuilder.withIdentity(triggerKey);// 触发器名,触发器组
            triggerBuilder.usingJobData(triggerData);

            Date effectiveStart = startTime == null || startTime.getTime() <= 0 ? new Date() : startTime;
            Date nTimeByCron = getNTimeByCron(cron, effectiveStart);
            if (nTimeByCron == null) {
                DEException.throwException(Translator.get("i18n_cron_no_future_fire"));
            }
            triggerBuilder.startAt(nTimeByCron);

            if (endTime != null) {
                if (endTime.before(nTimeByCron)) {
                    triggerBuilder.endAt(nTimeByCron);
                } else {
                    triggerBuilder.endAt(endTime);
                }
            } else {
                triggerBuilder.endAt(null);
            }

            triggerBuilder.withSchedule(CronScheduleBuilder.cronSchedule(cron));// 触发器时间设定

            Trigger trigger = triggerBuilder.build();// 创建Trigger对象

            scheduler.rescheduleJob(triggerKey, trigger);// 修改一个任务的触发时间
            Trigger.TriggerState state = scheduler.getTriggerState(triggerKey);
            if (state == Trigger.TriggerState.PAUSED) {
                scheduler.resumeTrigger(triggerKey);
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
    }

    /**
     * 修改simpleTrigger触发器的触发时间
     *
     * @param triggerKey
     * @param repeatIntervalTime
     * @throws SchedulerException
     */
    public void modifySimpleJobTime(TriggerKey triggerKey, int repeatIntervalTime) throws SchedulerException {

        try {

            LogUtil.info("modifySimpleJobTime: " + triggerKey.getName() + "," + triggerKey.getGroup());

            SimpleTrigger trigger = (SimpleTrigger) scheduler.getTrigger(triggerKey);

            if (trigger == null) {
                return;
            }

            long oldTime = trigger.getRepeatInterval();

            if (oldTime != repeatIntervalTime) {

                /** 方式一 ：调用 rescheduleJob 开始 */
                TriggerBuilder<Trigger> triggerBuilder = TriggerBuilder.newTrigger();// 触发器builder

                triggerBuilder.withIdentity(triggerKey);// 触发器名,触发器组

                triggerBuilder.withSchedule(SimpleScheduleBuilder.repeatHourlyForever(repeatIntervalTime));// 更新触发器的重复间隔时间

                triggerBuilder.startNow();// 立即执行

                trigger = (SimpleTrigger) triggerBuilder.build();// 创建Trigger对象

                scheduler.rescheduleJob(triggerKey, trigger);// 修改一个任务的触发时间
            }

        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public void modifySingleJobTime(TriggerKey triggerKey, Date date) throws SchedulerException {
        modifySingleJobTime(triggerKey, date, new JobDataMap());
    }

    private void modifySingleJobTime(TriggerKey triggerKey, Date date, JobDataMap triggerData) throws SchedulerException {
        try {

            LogUtil.info("modifySingleJobTime: " + triggerKey.getName() + "," + triggerKey.getGroup());

            Trigger trigger = scheduler.getTrigger(triggerKey);

            if (trigger == null) {
                return;
            }

            Date oldTime = trigger.getStartTime();

            if (oldTime.getTime() != date.getTime() || !trigger.getJobDataMap().equals(triggerData)) {

                TriggerBuilder<Trigger> triggerBuilder = TriggerBuilder.newTrigger();// 触发器builder

                triggerBuilder.withIdentity(triggerKey);// 触发器名,触发器组
                triggerBuilder.usingJobData(triggerData);

                triggerBuilder.startAt(date);

                trigger = triggerBuilder.build();// 创建Trigger对象

                scheduler.rescheduleJob(triggerKey, trigger);// 修改一个任务的触发时间
            }
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    /**
     * @param jobKey
     * @param triggerKey
     * @Title:
     * @Description: 根据job和trigger删除任务
     */
    public void removeJob(JobKey jobKey, TriggerKey triggerKey) {

        try {

            LogUtil.info("RemoveJob: " + jobKey.getName() + "," + jobKey.getGroup());

            scheduler.pauseTrigger(triggerKey);

            scheduler.unscheduleJob(triggerKey);

            scheduler.deleteJob(jobKey);

        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public Trigger readTrigger(TriggerKey key) {
        try {
            return scheduler.getTrigger(key);
        } catch (SchedulerException exception) {
            throw new IllegalStateException("Could not read the datasource trigger", exception);
        }
    }

    public void removeUncommittedEditTrigger(TriggerKey key, String executionId) {
        try {
            Trigger current = scheduler.getTrigger(key);
            if (current == null || !executionId.equals(current.getJobDataMap().getString(ExtractDataJob.UPDATE_EXECUTION_ID))) {
                return;
            }
            scheduler.unscheduleJob(key);
        } catch (SchedulerException exception) {
            throw new IllegalStateException("Could not remove the uncommitted datasource trigger", exception);
        }
    }

    public void removeUnchangedTrigger(Trigger previous) {
        try {
            Trigger current = scheduler.getTrigger(previous.getKey());
            if (current == null || !previous.getJobKey().equals(current.getJobKey())
                    || !Objects.equals(previous.getStartTime(), current.getStartTime())
                    || !Objects.equals(previous.getEndTime(), current.getEndTime())
                    || !sameSchedule(previous, current)
                    || !previous.getJobDataMap().equals(current.getJobDataMap())) {
                return;
            }
            scheduler.unscheduleJob(previous.getKey());
        } catch (SchedulerException exception) {
            throw new IllegalStateException("Could not retire the previous datasource trigger", exception);
        }
    }

    private boolean sameSchedule(Trigger previous, Trigger current) {
        if (previous instanceof CronTrigger cron && current instanceof CronTrigger other) {
            return cron.getCronExpression().equals(other.getCronExpression())
                    && cron.getTimeZone().equals(other.getTimeZone());
        }
        if (previous instanceof SimpleTrigger simple && current instanceof SimpleTrigger other) {
            return simple.getRepeatCount() == other.getRepeatCount() && simple.getRepeatInterval() == other.getRepeatInterval();
        }
        return false;
    }

    public static void startJobs(Scheduler sched) {
        try {
            sched.start();
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public void shutdownJobs(Scheduler sched) {
        try {
            if (!sched.isShutdown()) {
                sched.shutdown();
            }
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    /**
     * 若 Job 已存在但 Trigger 缺失（数据不一致，如 Trigger 被单独删除），
     * 先清理孤儿 Job，避免 scheduler.scheduleJob 因 JobKey 冲突抛出 ObjectAlreadyExistsException。
     */
    private void deleteJobIfExists(JobKey jobKey) throws SchedulerException {
        if (scheduler.checkExists(jobKey)) {
            scheduler.deleteJob(jobKey);
        }
    }

    /**
     * 新增或者修改 simpleJob
     *
     * @param jobKey
     * @param triggerKey
     * @param clz
     * @param intervalTime
     * @param jobDataMap
     * @throws SchedulerException
     */
    public void addOrUpdateSimpleJob(JobKey jobKey, TriggerKey triggerKey, Class clz,
                                     int intervalTime, JobDataMap jobDataMap) throws SchedulerException {

        if (scheduler.checkExists(triggerKey)) {
            modifySimpleJobTime(triggerKey, intervalTime);
        } else {
            deleteJobIfExists(jobKey);
            addSimpleJob(jobKey, triggerKey, clz, intervalTime, jobDataMap);
        }

    }

    public void addOrUpdateSingleJob(JobKey jobKey, TriggerKey triggerKey, Class clz,
                                     Date date, JobDataMap jobDataMap) throws DEException {
        addOrUpdateSingleJob(jobKey, triggerKey, clz, date, jobDataMap, new JobDataMap());
    }

    public void addOrUpdateSingleJob(JobKey jobKey, TriggerKey triggerKey, Class clz,
                                     Date date, JobDataMap jobDataMap, JobDataMap triggerData) throws DEException {
        try {
            if (scheduler.checkExists(triggerKey)) {
                modifySingleJobTime(triggerKey, date, triggerData);
            } else {
                deleteJobIfExists(jobKey);
                addSingleJob(jobKey, triggerKey, clz, date, jobDataMap, triggerData);
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
    }

    public void addOrUpdateSingleJob(JobKey jobKey, TriggerKey triggerKey, Class clz,
                                     Date date) throws SchedulerException {
        addOrUpdateSingleJob(jobKey, triggerKey, clz, date, null);
    }

    public void addOrUpdateSimpleJob(JobKey jobKey, TriggerKey triggerKey, Class clz, int intervalTime)
            throws SchedulerException {
        addOrUpdateSimpleJob(jobKey, triggerKey, clz, intervalTime, null);
    }

    /**
     * 添加或修改 cronJob
     *
     * @param jobKey
     * @param triggerKey
     * @param jobClass
     * @param cron
     * @param jobDataMap
     * @throws SchedulerException
     */
    public void addOrUpdateCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                                   Date endTime, JobDataMap jobDataMap) throws DEException {
        addOrUpdateCronJob(jobKey, triggerKey, jobClass, cron, startTime, endTime, jobDataMap, new JobDataMap());
    }

    public void addOrUpdateCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                                   Date endTime, JobDataMap jobDataMap, JobDataMap triggerData) throws DEException {
        LogUtil.info("AddOrUpdateCronJob: " + jobKey.getName() + "," + triggerKey.getGroup());
        try {
            if (scheduler.checkExists(triggerKey)) {
                modifyCronJobTime(triggerKey, cron, startTime, endTime, triggerData);
            } else {
                deleteJobIfExists(jobKey);
                addCronJob(jobKey, triggerKey, jobClass, cron, startTime, endTime, jobDataMap, triggerData);
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
    }

    public void addOrUpdateCronJob(JobKey jobKey, TriggerKey triggerKey, Class jobClass, String cron, Date startTime,
                                   Date endTime) throws SchedulerException {
        addOrUpdateCronJob(jobKey, triggerKey, jobClass, cron, startTime, endTime, null);
    }

    public JobDataMap getDefaultJobDataMap(String resourceId, String expression, String taskId, String updateType) {
        JobDataMap jobDataMap = new JobDataMap();
        jobDataMap.put("datasetTableId", resourceId);
        jobDataMap.put("taskId", taskId);
        jobDataMap.put("expression", expression);
        jobDataMap.put("updateType", updateType);
        return jobDataMap;
    }

    public Object getCurrentlyExecutingJobs() {
        Map<String, String> returnMap = new HashMap<>();
        try {
            List<JobExecutionContext> currentJobs = scheduler.getCurrentlyExecutingJobs();
            for (JobExecutionContext jobCtx : currentJobs) {
                String jobName = jobCtx.getJobDetail().getKey().getName();
                String groupName = jobCtx.getJobDetail().getJobClass().getName();

                returnMap.put("jobName", jobName);
                returnMap.put("groupName", groupName);
            }
        } catch (Exception e) {
            LogUtil.error(e);
        }

        return returnMap;
    }

    public static CronTrigger getCronTrigger(String cron) {
        if (!CronExpression.isValidExpression(cron)) {
            String msg = Translator.get("I18N_CRON_ERROR");
            DEException.throwException(msg + " : " + cron);
        }
        return TriggerBuilder.newTrigger().withIdentity("Calculate Date")
                .withSchedule(CronScheduleBuilder.cronSchedule(cron)).build();

    }

    public static Date getNTimeByCron(String cron, Date start) {
        CronTrigger trigger = getCronTrigger(cron);
        if (start == null) {
            start = trigger.getStartTime();
        }
        return trigger.getFireTimeAfter(start);
    }

    public void fireNow(String jobName, String jobGroup) throws SchedulerException {
        JobKey jobKey = new JobKey(jobName, jobGroup);
        scheduler.triggerJob(jobKey);
    }

    public void fireNow(JobKey jobKey) throws SchedulerException {
        scheduler.triggerJob(jobKey);
    }

    public boolean exist(JobKey jobKey) {
        try {
            return scheduler.checkExists(jobKey);
        } catch (SchedulerException e) {
            LogUtil.error(e.getMessage(), new Throwable(e));
            return false;
        }
    }

    public void clearByGroup(String groupName) throws Exception {
        Set<JobKey> jobKeys = scheduler.getJobKeys(GroupMatcher.groupEquals(groupName));
        Set<TriggerKey> triggerKeys = scheduler.getTriggerKeys(GroupMatcher.groupEquals(groupName));
        scheduler.pauseTriggers(GroupMatcher.groupEquals(groupName));
        scheduler.unscheduleJobs(new ArrayList<>(triggerKeys));
        scheduler.deleteJobs(new ArrayList<>(jobKeys));
    }

    /**
     * 添加或修改 simpleJob,自定义开始时间和结束时间
     *
     */
    public void addOrUpdateSimpleJobForCustomTime(JobKey jobKey, TriggerKey triggerKey, Class clz, Date startTime, Date endTime,
                                                  String period, JobDataMap jobDataMap) throws SchedulerException {

        if (scheduler.checkExists(triggerKey)) {
            modifySimpleJobTimeForCustomTime(triggerKey, period, startTime, endTime);
        } else {
            deleteJobIfExists(jobKey);
            addSimpleJobForCustomTime(jobKey, triggerKey, clz, period, startTime, endTime, jobDataMap);
        }

    }

    /**
     * 添加 simpleJob,自定义开始时间和结束时间
     *
     */
    public void addSimpleJobForCustomTime(JobKey jobKey, TriggerKey triggerKey, Class<? extends Job> cls,
                                          String period, Date startTime, Date endTime, JobDataMap jobDataMap)
            throws SchedulerException {
        JobDataMap dateMap = jobDataMap != null ? jobDataMap : new JobDataMap();
        dateMap.put("period", period);
        JobDetail jobDetail = JobBuilder.newJob(cls)
                .withIdentity(jobKey)
                .usingJobData(dateMap)
                .build();
        TriggerBuilder<SimpleTrigger> triggerBuilder = simpleJobTriggerBuilder(triggerKey, period, startTime, endTime);
        triggerBuilder.usingJobData(dateMap);
        scheduler.scheduleJob(jobDetail, triggerBuilder.build());
    }

    /**
     * 修改simpleTrigger触发器的触发时间,自定义开始时间和结束时间
     *
     */
    public void modifySimpleJobTimeForCustomTime(TriggerKey triggerKey, String period, Date startTime, Date endTime) {
        try {
            LogUtil.info("modifySimpleJobTimeForCustomTime: " + triggerKey.getName() + "," + triggerKey.getGroup());
            SimpleTrigger trigger = (SimpleTrigger) scheduler.getTrigger(triggerKey);
            if (trigger == null) {
                return;
            }
            Date oldStartTime = trigger.getStartTime();
            Date oldEndTime = trigger.getEndTime();
            String oldPeriod = trigger.getJobDataMap().getString("period");
            boolean startTimeChanged = !Objects.equals(oldStartTime, startTime);
            boolean endTimeChanged = !Objects.equals(oldEndTime, endTime);
            boolean periodChanged = !Objects.equals(oldPeriod, period);
            if (startTimeChanged || endTimeChanged || periodChanged) {
                TriggerBuilder<SimpleTrigger> triggerBuilder = simpleJobTriggerBuilder(triggerKey, period, startTime, endTime);
                triggerBuilder.usingJobData(trigger.getJobDataMap());
                scheduler.rescheduleJob(triggerKey, triggerBuilder.build());
            }
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    /**
     * 构建simpleTrigger
     *
     */
    private TriggerBuilder<SimpleTrigger> simpleJobTriggerBuilder(TriggerKey triggerKey, String period, Date startTime, Date endTime) {
        SimpleScheduleBuilder scheduleBuilder = SimpleScheduleBuilder.simpleSchedule();
        if (period != null && period.length() > 1) {
            String number = period.substring(0, period.length() - 1);
            char unit = period.charAt(period.length() - 1);
            switch (unit) {
                case 's':
                    scheduleBuilder.withIntervalInSeconds(Integer.parseInt(number));
                    break;
                case 'm':
                    scheduleBuilder.withIntervalInMinutes(Integer.parseInt(number));
                    break;
                case 'h':
                    scheduleBuilder.withIntervalInHours(Integer.parseInt(number));
                    break;
                case 'd':
                    scheduleBuilder.withIntervalInHours(Integer.parseInt(number) * 24);
                    break;
                default:
                    scheduleBuilder.withIntervalInMinutes(1);
            }
            scheduleBuilder.repeatForever();
        } else {
            scheduleBuilder.withIntervalInMinutes(1);
        }
        TriggerBuilder<SimpleTrigger> triggerBuilder = TriggerBuilder.newTrigger()
                .withIdentity(triggerKey)
                .withSchedule(scheduleBuilder);
        if (startTime != null) {
            triggerBuilder.startAt(startTime);
        } else {
            triggerBuilder.startNow();
        }
        triggerBuilder.endAt(endTime);
        return triggerBuilder;
    }

    /**
     * 获取间隔任务的下一次执行时间
     */
    public Long getNextSimpleTriggerTime(TriggerKey triggerKey, Date currentTime) {
        try {
            SimpleTrigger trigger = (SimpleTrigger) scheduler.getTrigger(triggerKey);
            if (trigger == null) {
                LogUtil.warn("getNextSimpleTriggerTime: " + triggerKey.getName() + "," + triggerKey.getGroup());
                return null;
            }
            LogUtil.debug("SimpleTriggerNextTime: " + triggerKey.getName() + "," + triggerKey.getGroup() + "," + trigger.getFireTimeAfter(currentTime));
            return trigger.getFireTimeAfter(currentTime) != null ? trigger.getFireTimeAfter(currentTime).getTime() : null;
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
        return null;
    }

    public void pauseTrigger(TriggerKey triggerKey) {
        try {
            Trigger trigger = scheduler.getTrigger(triggerKey);
            if (trigger != null) {
                scheduler.pauseTrigger(triggerKey);
            } else {
                LogUtil.warn("pauseTrigger: " + triggerKey.getName() + "," + triggerKey.getGroup());
            }
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }

    public void resumeTrigger(TriggerKey triggerKey) {
        try {
            Trigger trigger = scheduler.getTrigger(triggerKey);
            if (trigger != null) {
                scheduler.resumeTrigger(triggerKey);
            } else {
                LogUtil.warn("resumeTrigger: " + triggerKey.getName() + "," + triggerKey.getGroup());
            }
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
    }
}
