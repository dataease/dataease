package io.dataease.datasource.dao.auto.repository;

import io.dataease.commons.constants.TaskStatus;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;


public interface CoreDatasourceTaskLogRepository extends JpaRepository<CoreDatasourceTaskLog, Long>, JpaSpecificationExecutor<CoreDatasourceTaskLog> {

    boolean existsByDsIdAndTableNameAndFileFingerprintAndTaskStatus(Long dsId, String tableName,
                                                                    String fileFingerprint, String taskStatus);

    @Transactional
    default void deleteByStartTimeLessThan(long threshold){
        Specification<CoreDatasourceTaskLog> specification = (root, query, criteriaBuilder) ->
                criteriaBuilder.lessThan(root.get("startTime"), threshold);
        deleteAllInBatch(this.findAll(specification));
    }

    /**
     * 服务重启后，把孤儿数据源下仍处于执行中、且没有结束时间的同步日志标记为中断，
     * 避免 core_datasource_task_log 一直停留在 UnderExecution。
     */
    @Transactional
    default void markInterruptedByDsIds(List<Long> dsIds, String status, Long endTime) {
        if (dsIds == null || dsIds.isEmpty()) {
            return;
        }
        Specification<CoreDatasourceTaskLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("dsId").in(dsIds));
            predicates.add(cb.equal(root.get("taskStatus"), TaskStatus.UnderExecution.name()));
            predicates.add(cb.isNull(root.get("endTime")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        findAll(spec).forEach(log -> {
            log.setTaskStatus(status);
            log.setEndTime(endTime);
            log.setInfo((log.getInfo() == null ? "" : log.getInfo() + "\n") + "Interrupted by service restart");
            saveAndFlush(log);
        });
    }

}
