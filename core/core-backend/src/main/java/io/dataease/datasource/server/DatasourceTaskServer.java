package io.dataease.datasource.server;

import io.dataease.commons.constants.TaskStatus;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceTaskLogRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceTaskRepository;
import io.dataease.datasource.dao.auto.repository.QrtzTriggersRepository;
import io.dataease.datasource.dto.CoreDatasourceTaskDTO;
import io.dataease.datasource.manage.DatasourceScheduleManage;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.qrtz.dao.auto.repo.entity.QrtzTriggers;
import io.dataease.utils.IDUtils;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.LogUtil;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class DatasourceTaskServer {
    private static final int SCHEDULE_RESTORE_THREADS = 10;

    @Resource
    private CoreDatasourceTaskRepository coreDatasourceTaskRepository;
    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Resource
    private QrtzTriggersRepository qrtzTriggersRepository;
    @Resource
    private CoreDatasourceTaskLogRepository coreDatasourceTaskLogRepository;
    @Resource
    private DatasourceScheduleManage datasourceScheduleManage;
    @Lazy
    @Resource
    private DatasourceSyncManage datasourceSyncManage;


    public CoreDatasourceTask selectById(Long taskId) {
        return coreDatasourceTaskRepository.findById(taskId).orElse(null);
    }

    public List<CoreDatasourceTask> listAll() {
        return coreDatasourceTaskRepository.findAll();
    }

    public void restoreSchedules() {
        restoreSchedules(listAll());
    }

    /**
     * Quartz 使用数据库 JobStore，并发度需要保持较小；同时必须等待全部任务完成，
     * 避免后续启动阶段在数据源调度恢复完成前开始。
     */
    private void restoreSchedules(List<CoreDatasourceTask> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        AtomicInteger threadIndex = new AtomicInteger();
        ThreadFactory threadFactory = runnable -> new Thread(runnable,
                "datasource-schedule-restore-" + threadIndex.incrementAndGet());
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                SCHEDULE_RESTORE_THREADS,
                SCHEDULE_RESTORE_THREADS,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(list.size()),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy());
        try {
            List<Callable<Void>> tasks = new ArrayList<>(list.size());
            for (CoreDatasourceTask task : list) {
                tasks.add(() -> {
                    restoreSchedule(task);
                    return null;
                });
            }
            for (Future<Void> future : executor.invokeAll(tasks)) {
                try {
                    future.get();
                } catch (ExecutionException e) {
                    LogUtil.error("数据源调度恢复失败", e.getCause());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LogUtil.error("数据源调度恢复被中断", e);
        } finally {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private void restoreSchedule(CoreDatasourceTask task) {
        try {
            if (!StringUtils.equalsIgnoreCase(task.getSyncRate(), ScheduleType.RIGHTNOW.toString())) {
                if (task.getEndTime() != null && task.getEndTime() > 0) {
                    if (task.getEndTime() > System.currentTimeMillis()) {
                        datasourceSyncManage.addSchedule(task);
                    } else {
                        datasourceSyncManage.deleteSchedule(task);
                    }
                } else {
                    datasourceSyncManage.addSchedule(task);
                }
            }
        } catch (Exception e) {
            LogUtil.error("数据源调度恢复失败, taskId=" + task.getId(), e);
        }
    }

    public CoreDatasourceTask selectByDSId(Long dsId) {
        List<CoreDatasourceTask> coreDatasourceTasks = coreDatasourceTaskRepository.findByDsId(dsId);
        return CollectionUtils.isEmpty(coreDatasourceTasks) ? new CoreDatasourceTask() : coreDatasourceTasks.get(0);
    }

    public CoreDatasourceTaskLog lastSyncLogForTable(Long dsId, String tableName) {
        Specification<CoreDatasourceTaskLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("dsId"), dsId));
            if (tableName != null) {
                predicates.add(cb.equal(root.get("tableName"), tableName));
            }
            query.orderBy(cb.desc(root.get("startTime")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<CoreDatasourceTaskLog> logs = coreDatasourceTaskLogRepository.findAll(spec, PageRequest.of(0, 1)).getContent();
        if (!CollectionUtils.isEmpty(logs)) {
            return logs.get(0);
        } else {
            return null;
        }
    }

    public void deleteByDSId(Long dsId) {
        List<CoreDatasourceTask> coreDatasourceTasks = coreDatasourceTaskRepository.findByDsId(dsId);
        if (!CollectionUtils.isEmpty(coreDatasourceTasks)) {
            datasourceScheduleManage.deleteSchedule(coreDatasourceTasks.get(0));
        }
        coreDatasourceTaskRepository.deleteByDsId(dsId);
    }

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @org.springframework.transaction.annotation.Transactional
    public void insertForCreate(CoreDatasourceTask task) {
        task.setId(IDUtils.snowID());
        entityManager.persist(task);
        entityManager.flush();
    }

    @org.springframework.transaction.annotation.Transactional
    public void deleteCreatedTask(Long taskId, Long datasourceId) {
        entityManager.createQuery("delete from CoreDatasourceTask t where t.id = :id and t.dsId = :ds")
                .setParameter("id", taskId).setParameter("ds", datasourceId).executeUpdate();
    }

    public void insert(CoreDatasourceTask coreDatasourceTask) {
        coreDatasourceTask.setId(IDUtils.snowID());
        coreDatasourceTaskRepository.saveAndFlush(coreDatasourceTask);
    }

    public void delete(Long id) {
        coreDatasourceTaskRepository.deleteById(id);
    }

    public void update(CoreDatasourceTask coreDatasourceTask) {
        if (coreDatasourceTask.getId() == null) {
            coreDatasourceTask.setId(IDUtils.snowID());
            coreDatasourceTaskRepository.saveAndFlush(coreDatasourceTask);
        } else {
            coreDatasourceTaskRepository.saveAndFlush(coreDatasourceTask);
        }

    }

    public void updateByDsIds(List<Long> dsIds) {
        coreDatasourceTaskRepository.updateTaskStatusByDsIds(dsIds, TaskStatus.WaitingForExecution.name());
    }

    public void markUnderExecution(Long taskId) {
        coreDatasourceTaskRepository.updateTaskStatusAndLastExecTime(taskId, TaskStatus.UnderExecution.name(), System.currentTimeMillis());
    }

    public void markSchedulePending(Long taskId) {
        updateScheduleExtra(taskId, "PENDING", null);
    }

    public void markScheduleRegistered(Long taskId) {
        updateScheduleExtra(taskId, "REGISTERED", null);
    }

    public void markScheduleFailed(Long taskId, String error) {
        updateScheduleExtra(taskId, "FAILED", error);
    }

    public boolean isSchedulePendingOrFailed(Long taskId) {
        String state = scheduleState(taskId);
        return "PENDING".equals(state) || "FAILED".equals(state);
    }

    public List<CoreDatasourceTask> pendingScheduleTasks() {
        return coreDatasourceTaskRepository.findPendingScheduleTasks();
    }

    private void updateScheduleExtra(Long taskId, String state, String error) {
        java.util.Map<String, String> extra = new java.util.HashMap<>();
        extra.put("schedule", state);
        if (StringUtils.isNotBlank(error)) {
            extra.put("scheduleError", error);
        }
        coreDatasourceTaskRepository.updateExtraDataById(taskId, JsonUtil.toJSONString(extra).toString());
    }

    private String scheduleState(Long taskId) {
        CoreDatasourceTask task = selectById(taskId);
        if (task == null) {
            return null;
        }
        try {
            JsonNode node = JsonUtil.parseObject(task.getExtraData(), JsonNode.class);
            return node == null ? null : node.path("schedule").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    public void markInterruptedLogsByDsIds(List<Long> dsIds) {
        coreDatasourceTaskLogRepository.markInterruptedByDsIds(dsIds, TaskStatus.Error.name(), System.currentTimeMillis());
    }

    public void checkTaskIsStopped(CoreDatasourceTask coreDatasourceTask) {
        if (coreDatasourceTask.getEndTime() != null && coreDatasourceTask.getEndTime() > 0) {
            List<CoreDatasourceTaskDTO> dataSetTaskDTOS = taskWithTriggers(coreDatasourceTask.getId());
            if (CollectionUtils.isEmpty(dataSetTaskDTOS)) {
                return;
            }
            if (dataSetTaskDTOS.get(0).getNextExecTime() == null || dataSetTaskDTOS.get(0).getNextExecTime() <= 0) {
                coreDatasourceTaskRepository.updateTaskStatus(coreDatasourceTask.getId(), TaskStatus.Stopped.name());
            }
            if (dataSetTaskDTOS.get(0).getNextExecTime() != null && dataSetTaskDTOS.get(0).getNextExecTime() > coreDatasourceTask.getEndTime()) {
                coreDatasourceTaskRepository.updateTaskStatus(coreDatasourceTask.getId(), TaskStatus.Stopped.name());
            }
        }
    }

    public List<CoreDatasourceTaskDTO> taskWithTriggers(Long taskId) {
        Specification<QrtzTriggers> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("triggerName"), String.valueOf(taskId)));

            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return qrtzTriggersRepository.findAll(spec).stream().map(qrtzTriggers -> {
            CoreDatasourceTaskDTO coreDatasourceTaskDTO = new CoreDatasourceTaskDTO();
            coreDatasourceTaskDTO.setId(taskId);
            coreDatasourceTaskDTO.setNextExecTime(qrtzTriggers.getNextFireTime());
            return coreDatasourceTaskDTO;
        }).toList();
    }

    public synchronized boolean existUnderExecutionTask(Long datasourceId, Long taskId) {
        CoreDatasource coreDatasource = new CoreDatasource();
        coreDatasource.setId(datasourceId);
        coreDatasource.setTaskStatus(TaskStatus.UnderExecution.name());
        Example<CoreDatasource> example = Example.of(coreDatasource);

        boolean existSyncTask = coreDatasourceRepository.exists(example);
        if (!existSyncTask) {
            coreDatasourceTaskRepository.updateTaskStatusAndLastExecTime(taskId, TaskStatus.UnderExecution.name(), System.currentTimeMillis());
        }
        return existSyncTask;
    }

    public CoreDatasourceTaskLog initTaskLog(Long datasourceId, Long taskId, String tableName, String triggerType) {
        Long startTime = System.currentTimeMillis();
        CoreDatasourceTaskLog coreDatasourceTaskLog = new CoreDatasourceTaskLog();
        coreDatasourceTaskLog.setId(IDUtils.snowID());
        coreDatasourceTaskLog.setDsId(datasourceId);
        coreDatasourceTaskLog.setTaskId(taskId);
        coreDatasourceTaskLog.setTaskStatus(TaskStatus.UnderExecution.name());
        coreDatasourceTaskLog.setTriggerType(triggerType);
        coreDatasourceTaskLog.setStartTime(startTime);
        coreDatasourceTaskLog.setCreateTime(startTime);
        coreDatasourceTaskLog.setTableName(tableName);
        coreDatasourceTaskLog.setInfo("");
        coreDatasourceTaskLogRepository.saveAndFlush(coreDatasourceTaskLog);
        return coreDatasourceTaskLog;
    }

    public void saveLog(CoreDatasourceTaskLog coreDatasourceTaskLog) {
        coreDatasourceTaskLogRepository.saveAndFlush(coreDatasourceTaskLog);
    }

    public void updateTaskStatus(CoreDatasourceTask coreDatasourceTask) {
        CoreDatasourceTask record = new CoreDatasourceTask();
        if (coreDatasourceTask.getSyncRate().equalsIgnoreCase(ScheduleType.RIGHTNOW.name())) {
            record.setTaskStatus(TaskStatus.Stopped.name());
        } else {
            if (coreDatasourceTask.getEndTime() != null && coreDatasourceTask.getEndTime() > 0) {
                List<CoreDatasourceTaskDTO> dataSetTaskDTOS = taskWithTriggers(coreDatasourceTask.getId());
                if (CollectionUtils.isEmpty(dataSetTaskDTOS)) {
                    return;
                }
                if (dataSetTaskDTOS.get(0).getNextExecTime() == null || dataSetTaskDTOS.get(0).getNextExecTime() <= 0) {
                    record.setTaskStatus(TaskStatus.Stopped.name());
                } else {
                    record.setTaskStatus(TaskStatus.WaitingForExecution.name());
                }
            } else {
                record.setTaskStatus(TaskStatus.WaitingForExecution.name());
            }
        }
        coreDatasourceTaskRepository.updateTaskStatus(coreDatasourceTask.getId(), record.getTaskStatus());
    }

    public void cleanLog() {
        long expTime = Long.parseLong("30") * 24L * 3600L * 1000L;
        long threshold = System.currentTimeMillis() - expTime;
        coreDatasourceTaskLogRepository.deleteByStartTimeLessThan(threshold);
    }


    public enum ScheduleType {
        CRON, RIGHTNOW, SIMPLE_CRON, MANUAL
    }
}
