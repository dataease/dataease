package io.dataease.ai.audit;

import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.audit.AiAuditApi.Resource;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.result.ResultCode;
import io.dataease.system.manage.CorePermissionManage;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolve only resource IDs from retained audit rows already authorized for this viewer. */
@Component
public class AiAuditResources {
    private static final int IN_BATCH = 500;
    private final EntityManager em;
    private final AiAccess access;
    private final ObjectProvider<InteractiveAuthApi> authorization;
    private final CorePermissionManage permissions;
    private final ObjectProvider<DatasourceApi> datasources;
    private final ObjectProvider<DatasetGroupManage> datasets;

    public AiAuditResources(EntityManager em, AiAccess access, ObjectProvider<InteractiveAuthApi> authorization,
                            CorePermissionManage permissions, ObjectProvider<DatasourceApi> datasources,
                            ObjectProvider<DatasetGroupManage> datasets) {
        this.em = em;
        this.access = access;
        this.authorization = authorization;
        this.permissions = permissions;
        this.datasources = datasources;
        this.datasets = datasets;
    }

    public Map<String, Resource> datasources(Set<String> ids) {
        return resolve(ids, BusiResourceEnum.DATASOURCE);
    }

    public Map<String, Resource> datasets(Set<String> ids) {
        return resolve(ids, BusiResourceEnum.DATASET);
    }

    /** Verify the optional SQL editor attribution without changing admission to the assistant. */
    public String sqlDataset(AiAccess.Identity owner, Long id) {
        try {
            boolean licensed = owner.deployment().organizations();
            String registration = licensed
                    ? "exists (select r.id from PerBusiResource r where r.id=d.id and r.rtId=:type and r.leaf=true and r.orgRoot=false)"
                    : "not exists (select r.id from PerBusiResource r where r.id=d.id)";
            var query = em.createQuery("select d.id from CoreDatasetGroup d where d.id=:id and d.nodeType='dataset' and "
                    + registration, Long.class).setParameter("id", id);
            if (licensed) query.setParameter("type", BusiResourceEnum.DATASET.getFlag());
            if (query.getResultList().isEmpty() || !permitted(owner, BusiResourceEnum.DATASET, id, AuthEnum.MANAGE))
                return null;
            return id.toString();
        } catch (RuntimeException unavailable) {
            // Never record an unverified ID. The authorized datasource remains available in the audit.
            return null;
        }
    }

    private Map<String, Resource> resolve(Set<String> ids, BusiResourceEnum type) {
        if (ids.isEmpty()) return Map.of();
        var viewer = access.capture();
        access.verify(viewer, false);
        var request = new BusiNodeRequest();
        boolean source = type == BusiResourceEnum.DATASOURCE;
        request.setBusiFlag(source ? "datasource" : "dataset");
        request.setWeight(AuthEnum.READ.getWeight());
        var tree = source ? datasources.getObject().tree(request) : datasets.getObject().tree(request);
        var result = new HashMap<String, Resource>();
        collect(tree, "", ids, type, viewer, result);
        // A missing label can mean deletion, a different organization or revoked READ.
        // The existence query must never recover a name or ancestor outside the visible tree.
        var unresolved = new ArrayList<Long>();
        for (String id : ids) {
            if (result.containsKey(id)) continue;
            try {
                unresolved.add(Long.valueOf(id));
            } catch (NumberFormatException invalid) {
                result.put(id, new Resource(id, null, "FORBIDDEN", null));
            }
        }
        String query = source ? "select d.id from CoreDatasource d where d.id in :ids"
                : "select d.id from CoreDatasetGroup d where d.id in :ids";
        for (int start = 0; start < unresolved.size(); start += IN_BATCH) {
            var batch = unresolved.subList(start, Math.min(start + IN_BATCH, unresolved.size()));
            var existing = new HashSet<>(em.createQuery(query, Long.class).setParameter("ids", batch).getResultList());
            for (Long id : batch) {
                String status = existing.contains(id) ? "FORBIDDEN" : "DELETED";
                result.put(id.toString(), new Resource(id.toString(), null, status, null));
            }
        }
        access.verify(viewer, false);
        return result;
    }

    private void collect(List<BusiNodeVO> nodes, String prefix, Set<String> ids, BusiResourceEnum type,
                         AiAccess.Identity viewer, Map<String, Resource> result) {
        if (nodes == null) return;
        for (var node : nodes) {
            var id = node.getId();
            String name = node.getName();
            boolean visible = !node.isOrgRoot() && id != null && id > 0 && name != null && !name.isBlank()
                    && (node.getWeight() == null || node.getWeight() >= AuthEnum.READ.getWeight());
            if (!Boolean.TRUE.equals(node.getLeaf())) {
                collect(node.getChildren(), visible ? prefix + name + " / " : prefix, ids, type, viewer, result);
            } else if (visible && ids.contains(id.toString()) && permitted(viewer, type, id, AuthEnum.READ)) {
                result.put(id.toString(), new Resource(id.toString(), prefix + name, "AVAILABLE", name));
            }
        }
    }

    private boolean permitted(AiAccess.Identity viewer, BusiResourceEnum type, Long id, AuthEnum permission) {
        var request = new BusiPerCheckDTO(id, type, permission);
        try {
            if (!viewer.deployment().organizations()) return permissions.checkAuth(request);
            var auth = authorization.getIfAvailable();
            if (auth == null) throw AiErrors.error("permission_unconfirmed");
            auth.checkAuth(request);
            return true;
        } catch (DEException denied) {
            if (denied.getCode() == ResultCode.RESOURCE_NOT_EXIST.code()) return false;
            for (Throwable cause = denied; cause != null; cause = cause.getCause()) {
                if (cause instanceof DEException error
                        && (error.getCategory() == ErrorCategory.FORBIDDEN || error.getCategory() == ErrorCategory.NOT_FOUND))
                    return false;
            }
            throw denied;
        }
    }
}
