package io.dataease.visualization.dao.auto.mapper;

import io.dataease.dao.auto.entity.DataVisualizationInfo;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;


public interface DataVisualizationInfoRepository extends JpaRepository<DataVisualizationInfo, Long>, JpaSpecificationExecutor<DataVisualizationInfo> {

    interface ShareResource {
        Long getId();
        String getType();
        String getNodeType();
        Boolean getDeleteFlag();
        Long getOrgId();
    }

    @Query("select v.id as id, v.type as type, v.nodeType as nodeType, v.deleteFlag as deleteFlag, "
            + "v.orgId as orgId from DataVisualizationInfo v where v.id = :id")
    Optional<ShareResource> shareResource(@Param("id") Long id);

    @Transactional
    default void updateMobileLayout() {
        List<DataVisualizationInfo> dataVisualizationInfos = findAll();
        for (DataVisualizationInfo dv : dataVisualizationInfos) {
            dv.setMobileLayout(false);
        }
        saveAllAndFlush(dataVisualizationInfos);
    }

    @Transactional
    default void updateVersion() {
        List<DataVisualizationInfo> dataVisualizationInfos = findAll();
        for (DataVisualizationInfo dv : dataVisualizationInfos) {
            dv.setVersion(2);
        }
        saveAllAndFlush(dataVisualizationInfos);
    }

    @Transactional
    default void updateCheckVersion(String checkVersion) {
        List<DataVisualizationInfo> dataVisualizationInfos = findAll();
        for (DataVisualizationInfo dv : dataVisualizationInfos) {
            dv.setCheckVersion(checkVersion);
        }
        saveAllAndFlush(dataVisualizationInfos);
    }


    default List<Long> queryChildrenId(@Param("pid") Long pid) {
        // 存活(未删除)节点 deleteFlag=false;JPA 迁移时误写成 true 会导致收集不到子节点、递归删不掉子树
        Specification<DataVisualizationInfo> spec = (root, query, cb) ->
                cb.and(cb.equal(root.get("pid"), pid),
                        cb.or(cb.equal(root.get("deleteFlag"), false), cb.isNull(root.get("deleteFlag"))));
        return findAll(spec).stream()
                .map(DataVisualizationInfo::getId)
                .toList();
    }

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM DataVisualizationInfo v WHERE v.id = :id")
    Optional<DataVisualizationInfo> lockForSave(@Param("id") Long id);

    default Integer findDvInfoStats(@Param("dvId") Long dvId) {
        return findById(dvId)
                .map(DataVisualizationInfo::getStatus)
                .orElse(null);
    }

    default Optional<DataVisualizationInfo> findDvInfoEntity(Long dvId, String dvType) {
        Specification<DataVisualizationInfo> spec = (root, query, cb) ->
                cb.and(
                        cb.equal(root.get("deleteFlag"), false),
                        cb.equal(root.get("id"), String.valueOf(dvId)),
                        dvType == null ? cb.conjunction() : cb.equal(root.get("type"), dvType)
                );
        return findOne(spec);
    }

    List<DataVisualizationInfo> findByDeleteFlagAndNodeTypeAndStatusNot(boolean deleteFlag, String nodeType, Integer status);

    List<DataVisualizationInfo> findByPid(Long pid);

    default String queryComponentData(Long id) {
        return findById(id).map(DataVisualizationInfo::getComponentData).orElse(null);
    }

    @Modifying
    @Transactional
    @Query("UPDATE DataVisualizationInfo v SET v.checkVersion = :checkVersion WHERE v.id = :id")
    void updateCheckVersionById(@Param("id") Long id, @Param("checkVersion") String checkVersion);
}
