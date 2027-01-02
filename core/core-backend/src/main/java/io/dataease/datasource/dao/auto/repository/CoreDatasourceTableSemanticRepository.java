package io.dataease.datasource.dao.auto.repository;

import io.dataease.datasource.dao.auto.entity.CoreDatasourceTableSemantic;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CoreDatasourceTableSemanticRepository extends JpaRepository<CoreDatasourceTableSemantic, Long> {
    record TableSummary(String tableName, String description, String grain, String physicalLabel) {}

    List<TableSummary> findByDatasource_IdAndActiveTrueAndAvailableTrueOrderById(Long datasourceId, Pageable page);

    List<CoreDatasourceTableSemantic> findByDatasource_IdOrderById(Long datasourceId);

    Optional<CoreDatasourceTableSemantic> findByDatasource_IdAndTableName(Long datasourceId, String tableName);

    Optional<CoreDatasourceTableSemantic> findByIdAndDatasource_IdAndActiveTrue(Long id, Long datasourceId);
}
