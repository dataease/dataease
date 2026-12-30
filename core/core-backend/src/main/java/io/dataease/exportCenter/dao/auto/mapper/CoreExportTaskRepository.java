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

    /** 原子写入成功状态：只有仍处于 expected 且未取消的任务才能更新，防止后到的 SUCCESS 覆盖已接受的取消。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("update CoreExportTask t set t.exportStatus = :status, t.exportProgress = :progress, t.msg = :message, "
            + "t.fileSize = :fileSize, t.fileSizeUnit = :fileSizeUnit "
            + "where t.id = :id and t.exportStatus = :expected "
            + "and (t.cancelFlag is null or t.cancelFlag = false)")
    int transitionExportTask(@Param("id") String id,
                             @Param("expected") String expected,
                             @Param("status") String status,
                             @Param("progress") String progress,
                             @Param("message") String message,
                             @Param("fileSize") Double fileSize,
                             @Param("fileSizeUnit") String fileSizeUnit);

    default List<CoreExportTask> findByExportTimeLessThan(long threshold) {
        Specification<CoreExportTask> spec = (root, query, cb) ->
                cb.lessThan(root.get("exportTime"), threshold);
        return findAll(spec);
    }

    default List<CoreExportTask> findByExportStatusIn(List<String> statuses) {
        Specification<CoreExportTask> spec = (root, query, cb) -> root.get("exportStatus").in(statuses);
        return findAll(spec);
    }

    default List<CoreExportTask> findByCancelFlagTrue() {
        Specification<CoreExportTask> spec = (root, query, cb) -> cb.isTrue(root.get("cancelFlag"));
        return findAll(spec);
    }

    /** 失联节点上的未完成任务：按归属和旧状态原子转为失败可重试。 */
    @Modifying
    @Query("update CoreExportTask t set t.exportStatus = 'FAILED', t.exportProgress = '0', t.msg = :msg "
            + "where t.id = :id and t.exportMachineName = :machineName "
            + "and t.exportStatus in ('PENDING', 'IN_PROGRESS') "
            + "and (t.cancelFlag is null or t.cancelFlag = false)")
    int markExportTaskFailedIfOwned(@Param("id") String id,
                                    @Param("machineName") String machineName,
                                    @Param("msg") String msg);

    @Query("select t from CoreExportTask t where t.exportStatus in ('PENDING', 'IN_PROGRESS') or t.cancelFlag = true")
    List<CoreExportTask> findRecoveryCandidates();

    /** 接管失联节点的清理任务，保留删除标记直到目录清理成功。 */
    @Modifying
    @Query("update CoreExportTask t set t.exportMachineName = :newOwner "
            + "where t.id = :id and t.exportMachineName = :owner and t.cancelFlag = true")
    int takeOverCancelledTask(@Param("id") String id, @Param("owner") String owner, @Param("newOwner") String newOwner);

    @Transactional
    default void deleteByExportTimeLessThan(long threshold) {
        List<CoreExportTask> tasks = findByExportTimeLessThan(threshold);
        if (!tasks.isEmpty()) {
            deleteAll(tasks);
        }
    }
}
