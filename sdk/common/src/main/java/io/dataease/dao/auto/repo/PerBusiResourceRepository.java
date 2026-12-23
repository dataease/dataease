package io.dataease.dao.auto.repo;


import io.dataease.dao.auto.entity.PerBusiResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;


public interface PerBusiResourceRepository extends JpaRepository<PerBusiResource, Long>, JpaSpecificationExecutor<PerBusiResource> {
    interface ShareRegistration {
        Integer getRtId();
        Boolean getLeaf();
        Long getOrgId();
    }

    @Query("select r.rtId as rtId, r.leaf as leaf, r.orgId as orgId from PerBusiResource r where r.id = :id")
    Optional<ShareRegistration> shareRegistration(@Param("id") Long id);

    void deleteByOrgId(Long orgId);
    void deleteAllByIdIn(Collection<Long> ids);
    Long countByOrgId(Long orgId);
    boolean existsByIdAndRtId(Long id, Integer rtId);
}
