package io.dataease.datasource.dao.auto.repository;

import io.dataease.dao.auto.entity.CoreDatasource;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface CoreDatasourceRepository extends JpaRepository<CoreDatasource, Long>, JpaSpecificationExecutor<CoreDatasource> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from CoreDatasource d where d.id = :id")
    Optional<CoreDatasource> findByIdForUpdate(@Param("id") Long id);

    List<CoreDatasource> findByTaskStatus(String taskStatus);

    @Modifying
    @Transactional
    @Query("update CoreDatasource d set d.taskStatus = :taskStatus where d.id in :ids")
    void updateTaskStatusByIds(@Param("ids") List<Long> ids, @Param("taskStatus") String taskStatus);

    @Modifying
    @Transactional
    @Query("update CoreDatasource d set d.taskStatus = 'UnderExecution' where d.id = :id and (d.taskStatus is null or d.taskStatus <> 'UnderExecution')")
    int tryMarkUnderExecution(@Param("id") Long id);

    @Modifying
    @Transactional
    @Query("update CoreDatasource d set d.status = :status where d.id = :id")
    void updateStatusById(@Param("status") String status, @Param("id") Long id);

    @Modifying
    @Transactional
    @Query("update CoreDatasource d set d.qrtzInstance = :qrtzInstance where d.id = :id")
    void updateQrtzInstanceById(@Param("qrtzInstance") String qrtzInstance, @Param("id") Long id);

    @Modifying
    @Transactional
    @Query("update CoreDatasource d set d.updateTime = :updateTime, d.name = :name, d.updateBy = :updateBy where d.id = :id")
    void rename(@Param("id") Long id, @Param("updateTime") Long updateTime,
                @Param("name") String name, @Param("updateBy") Long updateBy);

    List<CoreDatasource> findByTypeNot(String type);
}
