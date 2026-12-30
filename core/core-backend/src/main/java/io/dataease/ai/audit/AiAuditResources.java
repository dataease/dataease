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
import jakarta.persistence.Tuple;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Resolve only resource IDs from retained audit rows already authorized for this viewer. */
@Component
public class AiAuditResources {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AiAuditResources.class);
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

    Lookup datasources() { return new Lookup(BusiResourceEnum.DATASOURCE); }

    Lookup datasets() { return new Lookup(BusiResourceEnum.DATASET); }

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
            LOG.warn("AI audit dataset verification unavailable, keeping datasource only ({})", unavailable.getClass().getSimpleName());
            return null;
        }
    }

    /** One resource type within one audit request. The filter and page share the same READ tree. */
    final class Lookup {
        private final BusiResourceEnum type;
        private final Map<String, Resource> verified = new HashMap<>();
        private final Set<String> checked = new HashSet<>();
        private List<BusiNodeVO> tree;

        // A null value means that the draft has not been saved.
        private final Map<String, String> drafts = new HashMap<>();

        private Lookup(BusiResourceEnum type) { this.type = type; }

        Set<String> matching(Set<String> refs, String term, String exactId) {
            var ids = resourceIds(refs);
            // Apply both fields to one resource, including the formal ID of a saved draft.
            if (exactId != null) ids.retainAll(Set.of(exactId));
            load(ids, term.toLowerCase(Locale.ROOT));
            var matches = new HashSet<String>();
            for (String ref : refs) {
                if (verified.containsKey(drafts.getOrDefault(ref, ref))) matches.add(ref);
            }
            return matches;
        }

        Map<String, Resource> resolve(Set<String> refs) {
            if (refs.isEmpty()) return Map.of();
            load(resourceIds(refs), null);
            var page = new HashMap<String, Resource>();
            for (String ref : refs) {
                var id = drafts.getOrDefault(ref, ref);
                page.put(ref, id == null ? new Resource(null, null, "UNSAVED", null) : verified.get(id));
            }
            return page;
        }

        private Set<String> resourceIds(Set<String> refs) {
            if (type == BusiResourceEnum.DATASOURCE) return new HashSet<>(refs);
            var pending = new ArrayList<String>();
            for (String ref : refs) {
                if (AiAuditDrafts.isDraft(ref) && !drafts.containsKey(ref)) {
                    pending.add(ref);
                    drafts.put(ref, null);
                }
            }
            for (int start = 0; start < pending.size(); start += IN_BATCH) {
                var batch = pending.subList(start, Math.min(start + IN_BATCH, pending.size()));
                for (var link : em.createQuery("select d.draftKey, d.datasetId from CoreAiAuditDraft d where d.draftKey in :keys", Tuple.class)
                        .setParameter("keys", batch).getResultList()) {
                    drafts.put(link.get(0, String.class), link.get(1, Long.class).toString());
                }
            }
            var ids = new HashSet<String>();
            for (String ref : refs) {
                var id = drafts.getOrDefault(ref, ref);
                if (id != null) ids.add(id);
            }
            return ids;
        }

        private void load(Set<String> ids, String term) {
            if (ids.isEmpty()) return;
            var viewer = access.capture();
            access.verify(viewer, false);
            if (tree == null) {
                var request = new BusiNodeRequest();
                request.setBusiFlag(type == BusiResourceEnum.DATASOURCE ? "datasource" : "dataset");
                request.setWeight(AuthEnum.READ.getWeight());
                tree = type == BusiResourceEnum.DATASOURCE ? datasources.getObject().tree(request) : datasets.getObject().tree(request);
                if (tree == null) tree = List.of();
            }
            if (!checked.containsAll(ids)) {
                var paths = new ArrayList<List<BusiNodeVO>>();
                collect(tree, new ArrayList<>(), ids, term, paths);
                // A directly granted leaf does not imply READ on its ancestors.
                var candidates = new HashSet<Long>();
                for (var path : paths) {
                    for (var node : path) candidates.add(node.getId());
                }
                var allowed = readable(viewer, candidates);
                for (var path : paths) {
                    var leaf = path.getLast();
                    if (!allowed.contains(leaf.getId())) continue;
                    String label = path.stream().filter(node -> allowed.contains(node.getId()))
                            .map(BusiNodeVO::getName).collect(Collectors.joining(" / "));
                    String id = leaf.getId().toString();
                    verified.put(id, new Resource(id, label, "AVAILABLE", leaf.getName()));
                }
            }
            // Only a displayed page needs to distinguish deleted resources from unreadable ones.
            if (term == null) unavailable(ids, type, verified);
            access.verify(viewer, false);
        }

        private Set<Long> readable(AiAccess.Identity viewer, Set<Long> ids) {
            if (ids.isEmpty()) return Set.of();
            if (viewer.deployment().organizations()) {
                var auth = authorization.getIfAvailable();
                if (auth == null) throw AiErrors.error("permission_unconfirmed");
                try {
                    var allowed = auth.readableAiAuditResources(type, ids);
                    if (allowed == null) throw AiErrors.error("permission_unconfirmed");
                    return allowed;
                } catch (UnsupportedOperationException legacy) {
                    // The previous extension only supports individual READ checks.
                }
            }
            var allowed = new HashSet<Long>();
            for (Long id : ids) {
                if (permitted(viewer, type, id, AuthEnum.READ)) allowed.add(id);
            }
            return allowed;
        }

        private void collect(List<BusiNodeVO> nodes, List<BusiNodeVO> path, Set<String> ids, String term,
                             List<List<BusiNodeVO>> matches) {
            if (nodes == null) return;
            for (var node : nodes) {
                var id = node.getId();
                String name = node.getName();
                boolean visible = !node.isOrgRoot() && id != null && id > 0 && name != null && !name.isBlank()
                        && (node.getWeight() == null || node.getWeight() >= AuthEnum.READ.getWeight());
                if (visible) path.add(node);
                if (!Boolean.TRUE.equals(node.getLeaf())) {
                    collect(node.getChildren(), path, ids, term, matches);
                } else if (visible && ids.contains(id.toString())
                        && (term == null || name.toLowerCase(Locale.ROOT).contains(term))
                        && checked.add(id.toString())) {
                    matches.add(List.copyOf(path));
                }
                if (visible) path.removeLast();
            }
        }
    }

    private void unavailable(Set<String> ids, BusiResourceEnum type, Map<String, Resource> result) {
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
        String query = type == BusiResourceEnum.DATASOURCE ? "select d.id from CoreDatasource d where d.id in :ids"
                : "select d.id from CoreDatasetGroup d where d.id in :ids";
        for (int start = 0; start < unresolved.size(); start += IN_BATCH) {
            var batch = unresolved.subList(start, Math.min(start + IN_BATCH, unresolved.size()));
            var existing = new HashSet<>(em.createQuery(query, Long.class).setParameter("ids", batch).getResultList());
            for (Long id : batch) {
                String status = existing.contains(id) ? "FORBIDDEN" : "DELETED";
                result.put(id.toString(), new Resource(id.toString(), null, status, null));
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
