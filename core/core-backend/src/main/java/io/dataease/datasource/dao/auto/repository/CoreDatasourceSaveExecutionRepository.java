package io.dataease.datasource.dao.auto.repository;

import io.dataease.datasource.dao.auto.entity.CoreDatasourceSaveExecution;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CoreDatasourceSaveExecutionRepository extends JpaRepository<CoreDatasourceSaveExecution, Long> {

    List<CoreDatasourceSaveExecution> findByDsIdOrderByCreateTimeDesc(Long dsId);

    interface Confirmation {
        Long getId();
        Long getUpdateTime();
    }

    Optional<Confirmation> findFirstByDsIdAndStepAndStatusAndUpdateTimeIsNotNullOrderByUpdateTimeDescIdDesc(
            Long dsId, String step, String status);

    List<CoreDatasourceSaveExecution> findByStatusAndLeaseTimeLessThan(String status, Long leaseTime);

    /** 仅当记录仍为 PENDING 且属于当前节点时更新步骤状态，并续约。 */
    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step = :step, e.status = :status, e.result = :result, "
            + "e.updateTime = :updateTime, e.leaseTime = :leaseTime "
            + "where e.id = :id and e.status = 'PENDING' and e.nodeId = :nodeId")
    int markPendingExecution(@Param("id") Long id,
                             @Param("nodeId") String nodeId,
                             @Param("step") String step,
                             @Param("status") String status,
                             @Param("result") String result,
                             @Param("updateTime") Long updateTime,
                             @Param("leaseTime") Long leaseTime);

    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step = 'COMMIT', e.configVersion = :version, "
            + "e.updateTime = :now, e.leaseTime = :leaseTime where e.id = :id and e.dsId = :dsId "
            + "and e.status = 'PENDING' and e.nodeId = :nodeId")
    int markPendingEditCommitted(@Param("id") Long id, @Param("dsId") Long dsId, @Param("nodeId") String nodeId,
                                 @Param("version") String version, @Param("now") long now,
                                 @Param("leaseTime") long leaseTime);

    /** Claim the owned plan and hold its write lock through execution and metadata commit. */
    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step='EXECUTE', e.updateTime=:now, e.leaseTime=:leaseTime "
            + "where e.id=:id and e.dsId=:dsId and e.nodeId=:nodeId and e.step='PLAN' "
            + "and e.status='PENDING' and e.leaseTime >= :now")
    int claimPendingEdit(@Param("id") Long id, @Param("dsId") Long dsId, @Param("nodeId") String nodeId,
                         @Param("now") long now, @Param("leaseTime") long leaseTime);

    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step='CONFIRM', e.status='SUCCESS', e.configVersion=:version, "
            + "e.result=null, e.updateTime=:now, e.leaseTime=:now where e.id=:id and e.dsId=:dsId "
            + "and e.nodeId=:node and e.status='PENDING'")
    int confirmPendingSave(@Param("id") Long id, @Param("dsId") Long dsId, @Param("node") String node,
                             @Param("version") String version, @Param("now") long now);

    interface CreateState {
        String getStatus();
        String getStep();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e.status as status, e.step as step from CoreDatasourceSaveExecution e "
            + "where e.id=:id and e.dsId=:dsId and e.nodeId=:node")
    Optional<CreateState> lockOwnedCreate(@Param("id") Long id, @Param("dsId") Long dsId,
                                          @Param("node") String node);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e.status as status, e.step as step from CoreDatasourceSaveExecution e "
            + "where e.id=:id and e.dsId=:dsId")
    Optional<CreateState> lockScheduledEdit(@Param("id") Long id, @Param("dsId") Long dsId);

    /** 仅当记录仍为 PENDING 且属于当前节点时写失败，保留首个失败原因。 */
    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step = :step, e.status = 'FAILED', e.result = :result, "
            + "e.updateTime = :updateTime "
            + "where e.id = :id and e.status = 'PENDING' and e.nodeId = :nodeId")
    int markPendingExecutionFailed(@Param("id") Long id,
                                   @Param("nodeId") String nodeId,
                                   @Param("step") String step,
                                   @Param("result") String result,
                                   @Param("updateTime") Long updateTime);

    /** 租约过期且仍为 PENDING 时，由启动恢复原子标记失败。 */
    @Modifying
    @Query("update CoreDatasourceSaveExecution e set e.step = 'RECOVERY', e.status = 'FAILED', e.result = :result, "
            + "e.updateTime = :updateTime "
            + "where e.id = :id and e.status = 'PENDING' and e.leaseTime < :now")
    int markExpiredPendingFailed(@Param("id") Long id,
                                 @Param("result") String result,
                                 @Param("updateTime") Long updateTime,
                                 @Param("now") Long now);
}
