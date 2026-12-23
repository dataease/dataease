package io.dataease.datasource.manage;

import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceSaveExecution;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceSaveExecutionRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.exportCenter.manage.ExportNodeIdentity;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.LockedResourceManageCheck;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.result.ResultCode;
import io.dataease.utils.IDUtils;
import jakarta.annotation.Resource;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 数据源保存编排：外部操作、配置提交与执行记录管理。
 */
@Component
public class DatasourceSaveOrchestrator {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    /** 保存执行租约时长：超过该时间未续约才允许其他节点启动恢复。 */
    public static final long LEASE_MILLIS = 30 * 60 * 1000L;

    @Resource
    private DataSourceManage dataSourceManage;
    @Resource
    private CoreResourceMoveStore resourceMoveStore;
    @Resource
    private ResourceMoveGuard resourceMoveGuard;
    @Resource
    private LockedResourceManageCheck lockedResourceManageCheck;

    @Resource
    private CoreDatasourceSaveExecutionRepository executionRepository;
    @Resource
    private CoreDatasourceRepository datasourceRepository;
    @Resource
    private ExportNodeIdentity exportNodeIdentity;

    public record CreateExecution(Long id, String nodeId) { }

    @Transactional
    public CreateExecution beginCreate(Long dsId, String configVersion) {
        var execution = new CreateExecution(IDUtils.snowID(), currentNodeId());
        saveExecution(execution.id(), dsId, configVersion, "PLAN", STATUS_PENDING, null, execution.nodeId());
        return execution;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitCreate(DatasourceDTO dto, Long executionId, Long expectedOrgId) {
        return commitPlannedCreate(dto, new CreateExecution(executionId, currentNodeId()), expectedOrgId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitPlannedCreate(DatasourceDTO dto, CreateExecution execution, Long expectedOrgId) {
        resourceMoveGuard.lock();
        Long org = resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASOURCE, dto.getPid());
        if (!Objects.equals(org, expectedOrgId)) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        return persistCreate(dto, execution.id(), execution.nodeId());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitCreate(DatasourceDTO dto) {
        return commitCreate(dto, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitCreate(DatasourceDTO dto, Long executionId) {
        resourceMoveGuard.lock();
        resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASOURCE, dto.getPid());
        return persistCreate(dto, executionId, currentNodeId());
    }

    private Long persistCreate(DatasourceDTO dto, Long executionId, String node) {
        String configVersion = dto.getUpdateTime() == null ? null : String.valueOf(dto.getUpdateTime());
        if (executionId == null) {
            dataSourceManage.innerSave(dto);
            Long generatedId = IDUtils.snowID();
            saveExecution(generatedId, dto.getId(), configVersion, "COMMIT", STATUS_PENDING, null);
            return generatedId;
        }
        if (datasourceRepository.existsById(dto.getId())
                || executionRepository.confirmPendingSave(executionId, dto.getId(), node,
                        configVersion, System.currentTimeMillis()) != 1) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        dataSourceManage.innerSave(dto);
        return executionId;
    }

    public enum CreateOutcome { COMMITTED, NOT_COMMITTED, UNKNOWN }

    /** Serialize with both a possibly delayed commit and execution recovery before allowing compensation. */
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED)
    public CreateOutcome resolveCreateFailure(CreateExecution attempt, Long datasourceId, String step, String cause) {
        resourceMoveGuard.lock();
        Long executionId = attempt.id();
        String node = attempt.nodeId();
        var execution = executionRepository.lockOwnedCreate(executionId, datasourceId, node).orElse(null);
        if (execution == null) return CreateOutcome.UNKNOWN;
        if (datasourceRepository.existsById(datasourceId)) {
            return STATUS_SUCCESS.equals(execution.getStatus()) && "CONFIRM".equals(execution.getStep())
                    ? CreateOutcome.COMMITTED : CreateOutcome.UNKNOWN;
        }
        if (STATUS_FAILED.equals(execution.getStatus())) return CreateOutcome.NOT_COMMITTED;
        if (STATUS_PENDING.equals(execution.getStatus()) && executionRepository.markPendingExecutionFailed(
                executionId, node, step, cause, System.currentTimeMillis()) == 1) return CreateOutcome.NOT_COMMITTED;
        return CreateOutcome.UNKNOWN;
    }

    @Transactional
    public void commitStatus(CoreDatasource resource, String status) {
        resourceMoveGuard.lock();
        CoreDatasource update = new CoreDatasource();
        update.setId(resource.getId());
        update.setName(resource.getName());
        update.setType(resource.getType());
        update.setStatus(status);
        dataSourceManage.innerEditStatus(update);
    }

    @Transactional
    public Long begin(Long dsId, String configVersion) {
        Long executionId = IDUtils.snowID();
        saveExecution(executionId, dsId, configVersion, "PLAN", STATUS_PENDING, null);
        return executionId;
    }

    public record EditSource(Long id, Long pid, String name, String type, Long version,
                             String configurationDigest, String status) {
        public static EditSource of(DatasourceDTO source) {
            return new EditSource(source.getId(), source.getPid(), source.getName(), source.getType(),
                    source.getUpdateTime(), digest(source.getConfiguration()), source.getStatus());
        }

        static String digest(String configuration) {
            return configuration == null ? null : DigestUtils.sha256Hex(configuration);
        }

        boolean sameLocation(EditSource current) {
            return current != null && Objects.equals(id, current.id) && Objects.equals(pid, current.pid);
        }

        boolean sameConfiguration(EditSource current) {
            return sameLocation(current)
                    && Objects.equals(name, current.name) && Objects.equals(type, current.type)
                    && Objects.equals(version, current.version) && Objects.equals(configurationDigest, current.configurationDigest);
        }
    }

    @FunctionalInterface
    public interface EditEffect {
        void execute() throws Exception;
    }

    public static final class EditExecution {
        private final Long id;
        private final List<Runnable> afterCommit = new ArrayList<>();
        private final List<Runnable> retireAfterCommit = new ArrayList<>();
        private final List<Runnable> afterRollback = new ArrayList<>();
        private int outcome = TransactionSynchronization.STATUS_UNKNOWN;

        public EditExecution(Long id) { this.id = id; }
        public Long id() { return id; }
        void afterCommit(Runnable action) { afterCommit.add(action); }
        void retireAfterCommit(Runnable action) { retireAfterCommit.add(action); }
        void afterRollback(Runnable action) { afterRollback.add(action); }

        public boolean hasScheduleChanges() {
            return switch (outcome) {
                case TransactionSynchronization.STATUS_COMMITTED -> !afterCommit.isEmpty() || !retireAfterCommit.isEmpty();
                case TransactionSynchronization.STATUS_ROLLED_BACK -> !afterRollback.isEmpty();
                default -> false;
            };
        }
    }

    public static final class EditFailure extends RuntimeException {
        private final String step;
        private final boolean updateStatus;

        private EditFailure(String step, Exception cause, boolean updateStatus) {
            super(cause.getMessage(), cause);
            this.step = step;
            this.updateStatus = updateStatus;
        }

        public static EditFailure tableCreate(String message) {
            return new EditFailure("TABLE_CREATE", new DEException(ResultCode.SYSTEM_INNER_ERROR.code(), message), false);
        }

        public static EditFailure calciteUpdate(Exception error) {
            var failure = new DEException(ResultCode.SYSTEM_INNER_ERROR.code(), error.getMessage());
            return new EditFailure("CALCITE_UPDATE", failure, true);
        }

        public String step() { return step; }
        public boolean updateStatus() { return updateStatus; }
    }

    /** Hold the same guard from admission through external writes and the local commit. */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void executePlannedEdit(EditSource expected, CoreDatasource record, EditExecution execution,
                                   String nodeType, EditEffect effect) {
        if (!TransactionAspectSupport.currentTransactionStatus().isNewTransaction()) {
            throw new IllegalStateException("Datasource update requires an outermost metadata transaction");
        }
        Long executionId = execution.id();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                execution.outcome = status;
            }
        });
        resourceMoveGuard.lock();
        lockedResourceManageCheck.check(record.getId(), BusiResourceEnum.DATASOURCE, false);
        dataSourceManage.checkEditForCommit(record, nodeType);
        long now = System.currentTimeMillis();
        if (executionRepository.claimPendingEdit(executionId, record.getId(), currentNodeId(), now, now + LEASE_MILLIS) != 1) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        try {
            effect.execute();
        } catch (EditFailure failure) {
            throw failure;
        } catch (Exception failure) {
            throw new EditFailure("EXECUTE", failure, false);
        }
        try {
            dataSourceManage.innerEdit(record);
            long confirmedAt = latestConfirmedSave(record.getId())
                    .map(previous -> Math.max(System.currentTimeMillis(), previous.getUpdateTime() + 1))
                    .orElseGet(System::currentTimeMillis);
            if (executionRepository.confirmPendingSave(executionId, record.getId(), currentNodeId(),
                    String.valueOf(record.getUpdateTime()), confirmedAt) != 1) {
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
        } catch (RuntimeException failure) {
            throw new EditFailure("COMMIT", failure, false);
        }
    }

    /** Wait for the edit transaction, releasing the execution lock before the worker reads or extracts data. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean awaitCommittedEdit(Long datasourceId, Long executionId) {
        // No execution record means the schedule was published independently of an edit transaction,
        // so there is nothing to wait for; only block while the pending edit record still exists.
        return executionRepository.lockScheduledEdit(executionId, datasourceId)
                .map(state -> STATUS_SUCCESS.equals(state.getStatus()) && "CONFIRM".equals(state.getStep()))
                .orElse(true);
    }

    /** Run from the caller after the transaction proxy has returned and released its connection. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void finishEditSchedule(Long datasourceId, EditExecution edit) {
        if (!edit.hasScheduleChanges()) return;
        resourceMoveGuard.lock();
        if (edit.outcome == TransactionSynchronization.STATUS_ROLLED_BACK) {
            edit.afterRollback.forEach(Runnable::run);
            return;
        }
        if (dataSourceManage.lockEditSource(datasourceId) == null) return;
        // Moves and renames change the business timestamp, but only a later save supersedes this schedule.
        if (latestConfirmedSave(datasourceId).map(state -> Objects.equals(state.getId(), edit.id())).orElse(false)) {
            edit.afterCommit.forEach(Runnable::run);
        }
        edit.retireAfterCommit.forEach(Runnable::run);
    }

    private Optional<CoreDatasourceSaveExecutionRepository.Confirmation> latestConfirmedSave(Long datasourceId) {
        return executionRepository.findFirstByDsIdAndStepAndStatusAndUpdateTimeIsNotNullOrderByUpdateTimeDescIdDesc(datasourceId,
                "CONFIRM", STATUS_SUCCESS);
    }

    /** Preserve the connection-refresh error without overwriting a newer edit or status. */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void markEditErrorIfCurrent(EditSource expected) {
        resourceMoveGuard.lock();
        lockedResourceManageCheck.check(expected.id(), BusiResourceEnum.DATASOURCE, false);
        var current = dataSourceManage.lockEditSource(expected.id());
        if (!expected.sameConfiguration(current) || !Objects.equals(expected.status(), current.status())) return;
        var status = new CoreDatasource();
        status.setId(current.id());
        status.setName(current.name());
        status.setType(current.type());
        commitStatus(status, "Error");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitEdit(CoreDatasource record) {
        return commitEdit(record, null, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitEdit(CoreDatasource record, Long executionId) {
        return commitEdit(record, executionId, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long commitEdit(CoreDatasource record, Long executionId, String nodeType) {
        dataSourceManage.checkEditForCommit(record, nodeType);
        return persistEdit(record, executionId);
    }

    private Long persistEdit(CoreDatasource record, Long executionId) {
        dataSourceManage.innerEdit(record);
        String configVersion = String.valueOf(record.getUpdateTime());
        if (executionId == null) {
            Long generatedId = IDUtils.snowID();
            saveExecution(generatedId, record.getId(), configVersion, "COMMIT", STATUS_PENDING, null);
            return generatedId;
        }
        long now = System.currentTimeMillis();
        if (executionRepository.markPendingEditCommitted(executionId, record.getId(), currentNodeId(),
                configVersion, now, now + LEASE_MILLIS) != 1) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        return executionId;
    }

    @Transactional
    public void mark(Long executionId, String step, String status, String result) {
        if (executionId == null) {
            return;
        }
        long now = System.currentTimeMillis();
        executionRepository.markPendingExecution(executionId, currentNodeId(), step, status, result, now, now + LEASE_MILLIS);
    }

    /** 只在当前节点仍拥有该 PENDING 记录时写失败，保留首个失败步骤与原因。 */
    @Transactional
    public boolean markFailure(Long executionId, String step, String result) {
        if (executionId == null) {
            return false;
        }
        return executionRepository.markPendingExecutionFailed(executionId, currentNodeId(), step, result,
                System.currentTimeMillis()) == 1;
    }

    public List<CoreDatasourceSaveExecution> expiredPendingExecutions(long now) {
        return executionRepository.findByStatusAndLeaseTimeLessThan(STATUS_PENDING, now);
    }

    /** 启动恢复：仅当租约已过期且记录仍为 PENDING 时原子标记失败。 */
    @Transactional
    public int markExpiredPendingFailed(Long executionId, String result, long now) {
        if (executionId == null) {
            return 0;
        }
        return executionRepository.markExpiredPendingFailed(executionId, result, now, now);
    }

    private void saveExecution(Long executionId, Long dsId, String configVersion, String step, String status, String result) {
        saveExecution(executionId, dsId, configVersion, step, status, result, currentNodeId());
    }

    private void saveExecution(Long executionId, Long dsId, String configVersion, String step, String status,
                               String result, String node) {
        CoreDatasourceSaveExecution execution = new CoreDatasourceSaveExecution();
        execution.setId(executionId);
        execution.setDsId(dsId);
        execution.setConfigVersion(configVersion);
        execution.setStep(step);
        execution.setStatus(status);
        execution.setResult(result);
        execution.setRetryCount(0);
        long now = System.currentTimeMillis();
        execution.setCreateTime(now);
        execution.setUpdateTime(now);
        execution.setNodeId(node);
        execution.setLeaseTime(now + LEASE_MILLIS);
        executionRepository.save(execution);
    }

    private String currentNodeId() {
        return exportNodeIdentity.currentInstanceId();
    }

}
