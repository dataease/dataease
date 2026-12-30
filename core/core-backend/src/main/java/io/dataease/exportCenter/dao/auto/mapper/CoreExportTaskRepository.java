package io.dataease.exportCenter.dao.auto.mapper;

import io.dataease.dao.auto.entity.CoreExportTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;
import java.util.Optional;


public interface CoreExportTaskRepository extends JpaRepository<CoreExportTask, String>, JpaSpecificationExecutor<CoreExportTask> {

    String RUNNING_SPREADSHEET_ATTEMPT = " from CoreExportTask t where t.id = :id and t.userId = :uid"
            + " and t.exportMachineName = :machine and t.exportTime = :accepted and t.exportFromType = 'spreadsheet'"
            + " and t.exportStatus = 'IN_PROGRESS' and (t.cancelFlag is null or t.cancelFlag = false)";

    @Query("select t" + RUNNING_SPREADSHEET_ATTEMPT)
    Optional<CoreExportTask> findRunningSpreadsheetAttempt(@Param("id") String id, @Param("uid") Long uid,
            @Param("machine") String machine, @Param("accepted") Long accepted);

    @Query("select count(t)" + RUNNING_SPREADSHEET_ATTEMPT)
    long countRunningSpreadsheetAttempt(@Param("id") String id, @Param("uid") Long uid,
            @Param("machine") String machine, @Param("accepted") Long accepted);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CoreExportTask t where t.id = :id and t.userId = :uid")
    Optional<CoreExportTask> lockOwnedTask(@Param("id") String id, @Param("uid") Long uid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CoreExportTask t where t.userId = :uid and (t.cancelFlag is null or t.cancelFlag = false) "
            + "and (:status = 'ALL' or t.exportStatus = :status) order by t.id")
    List<CoreExportTask> lockVisibleTasks(@Param("uid") Long uid, @Param("status") String status);

    /** 任务删除、跨节点取消或失联恢复后，迟到的生成结果不能重新发布。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("update CoreExportTask t set t.exportStatus = :status, t.msg = :message "
            + "where t.id = :id and t.exportMachineName = :machine and t.exportTime = :accepted "
            + "and t.exportStatus = :expected and (t.cancelFlag is null or t.cancelFlag = false)")
    int transitionExportAttempt(@Param("id") String id, @Param("machine") String machine,
                                  @Param("accepted") Long accepted,
                                  @Param("expected") String expected, @Param("status") String status,
                                  @Param("message") String message);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("update CoreExportTask t set t.exportProgress = :progress, t.msg = :message "
            + "where t.id = :id and t.exportMachineName = :machine and t.exportTime = :accepted "
            + "and t.exportStatus = 'IN_PROGRESS' and (t.cancelFlag is null or t.cancelFlag = false)")
    int progressExportAttempt(@Param("id") String id, @Param("machine") String machine,
                              @Param("accepted") Long accepted, @Param("progress") String progress,
                              @Param("message") String message);

    default List<CoreExportTask> findByExportTimeLessThan(long threshold) {
        Specification<CoreExportTask> spec = (root, query, cb) ->
                cb.lessThan(root.get("exportTime"), threshold);
        return findAll(spec);
    }

    default List<CoreExportTask> findByCancelFlagTrue() {
        Specification<CoreExportTask> spec = (root, query, cb) -> cb.isTrue(root.get("cancelFlag"));
        return findAll(spec);
    }

    // 恢复只读取归属和轮次，避免定时扫描加载任务参数和工作簿信息。
    interface RecoveryCandidate {
        String getId();
        String getExportMachineName();
        Long getExportTime();
        Boolean getCancelFlag();
    }

    String RECOVERY_COLUMNS = "select t.id as id, t.exportMachineName as exportMachineName, "
            + "t.exportTime as exportTime, t.cancelFlag as cancelFlag from CoreExportTask t ";

    @Query(RECOVERY_COLUMNS + "where t.exportStatus in ('PENDING', 'IN_PROGRESS') or t.cancelFlag = true")
    List<RecoveryCandidate> findRecoveryCandidates();

    @Query(RECOVERY_COLUMNS + "where t.exportMachineName = :owner and t.exportTime <= :cutoff "
            + "and t.exportStatus in ('PENDING', 'IN_PROGRESS') and (t.cancelFlag is null or t.cancelFlag = false)")
    List<RecoveryCandidate> findLocalCandidates(@Param("owner") String owner, @Param("cutoff") long cutoff);

    String SAME_ATTEMPT = "where t.id = :id and (t.exportMachineName = :owner "
            + "or (t.exportMachineName is null and :owner is null)) "
            + "and (t.exportTime = :accepted or (t.exportTime is null and :accepted is null)) ";

    @Modifying
    @Query("update CoreExportTask t set t.exportStatus = 'FAILED', t.exportProgress = '0', t.msg = :msg "
            + SAME_ATTEMPT + "and t.exportStatus in ('PENDING', 'IN_PROGRESS') "
            + "and (t.cancelFlag is null or t.cancelFlag = false)")
    int markExportTaskFailedIfOwned(@Param("id") String id, @Param("owner") String owner,
                                    @Param("accepted") Long accepted, @Param("msg") String msg);

    @Modifying
    @Query("update CoreExportTask t set t.exportMachineName = :newOwner " + SAME_ATTEMPT + "and t.cancelFlag = true")
    int takeOverCancelledTask(@Param("id") String id, @Param("owner") String owner,
                              @Param("accepted") Long accepted, @Param("newOwner") String newOwner);

    @Transactional
    default void deleteByExportTimeLessThan(long threshold) {
        List<CoreExportTask> tasks = findByExportTimeLessThan(threshold);
        if (!tasks.isEmpty()) {
            deleteAll(tasks);
        }
    }
}
