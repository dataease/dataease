package io.dataease.resource;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.commons.constants.OptConstants;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.CoreDatasetGroup;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.dao.auto.entity.QPerBusiResource;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.resource.move.ResourcePermissionRead;
import jakarta.annotation.Resource;
import io.dataease.resource.move.ResourceMoveCommand;
import io.dataease.resource.move.ResourceMoveCoordinator;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.resource.move.ResourceMoveOptions;
import io.dataease.resource.move.ResourceMovePlan;
import io.dataease.visualization.dao.auto.entity.QSnapshotDataVisualizationInfo;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Objects;

/** Business metadata only. The coordinator owns authorization, locking and the enclosing transaction. */
@Component
public class CoreResourceMoveStore {
    private static final int PAGE = 500;
    private final JPAQueryFactory query;
    private final ResourceMoveCoordinator coordinator;
    private final CoreOptRecentManage recent;

    public CoreResourceMoveStore(JPAQueryFactory query, ResourceMoveCoordinator coordinator,
                                 CoreOptRecentManage recent, ResourceMoveGuard guard) {
        this.query = query;
        this.coordinator = coordinator;
        this.recent = recent;
    }

    @Resource
    private RootFolderCreatePermissionManage createPermission;
    @Resource
    private ResourcePermissionRead permissionRead;

    /** Snapshot the destination while preparing a creation and check it again under the structure lock. */
    public Long checkCreationDestination(BusiResourceEnum type, Long targetId) {
        return permissionRead.consistent(() -> {
            createPermission.check(targetId, type);
            if (targetId == null || targetId == 0) return null;
            var per = QPerBusiResource.perBusiResource;
            var target = query.select(per.orgId, per.orgRoot, per.leaf, per.rtId).from(per)
                    .where(per.id.eq(targetId)).fetchOne();
            boolean enterprise = LicenseUtil.licenseValid();
            if (enterprise && (target == null || !Objects.equals(target.get(per.rtId), type.getFlag())
                    || !Boolean.FALSE.equals(target.get(per.leaf)))) throw conflict();
            if (!enterprise && target != null && Objects.equals(target.get(per.rtId), type.getFlag())) {
                throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
            }
            BusinessTable business = new BusinessTable(type);
            if ((!enterprise || !Boolean.TRUE.equals(target.get(per.orgRoot))) &&
                    !"folder".equals(query.select(business.nodeType).from(business.table)
                            .where(business.id.eq(targetId), business.visibleType()).fetchOne())) throw conflict();
            return enterprise ? target.get(per.orgId) : null;
        });
    }

    public void move(BusiResourceEnum type, Long id, Long pid, ResourceMoveOptions options) {
        coordinator.execute(ResourceMoveCommand.of(type, id, pid, options), plan ->
                new BusinessTable(type).move(id, pid, options, plan));
    }

    private final class BusinessTable {
        final BusiResourceEnum type;
        final boolean visualization;
        final Map<Long, Long> dashboardRoots = new HashMap<>();
        final PathBuilder<?> table;
        final NumberPath<Long> id;
        final NumberPath<Long> pid;
        final StringPath name;
        final StringPath nodeType;

        BusinessTable(BusiResourceEnum type) {
            this.type = type;
            visualization = type == BusiResourceEnum.PANEL || type == BusiResourceEnum.SCREEN;
            table = new PathBuilder<>(switch (type) {
                case PANEL, SCREEN -> DataVisualizationInfo.class;
                case DATASET -> CoreDatasetGroup.class;
                case DATASOURCE -> CoreDatasource.class;
                default -> throw invalid();
            }, "resource");
            id = table.getNumber("id", Long.class);
            pid = table.getNumber("pid", Long.class);
            name = table.getString("name");
            nodeType = table.getString(type == BusiResourceEnum.DATASOURCE ? "type" : "nodeType");
        }

        BooleanExpression visibleType() {
            return visualization ? table.getString("type").eq(visualizationType()).and(active()) : null;
        }

        String visualizationType() {
            return type == BusiResourceEnum.PANEL ? "dashboard" : "dataV";
        }

        BooleanExpression active() {
            return visualization ? table.getBoolean("deleteFlag").isNull().or(table.getBoolean("deleteFlag").isFalse()) : null;
        }

        void move(Long sourceId, Long targetId, ResourceMoveOptions options, ResourceMovePlan plan) {
            Tuple source = query.select(pid, name, nodeType).from(table)
                    .where(id.eq(sourceId), visibleType()).fetchOne();
            if (source == null || source.get(pid) == null || source.get(pid) < 0) throw invalid();
            Long storedPid = source.get(pid);
            Long sourceParent = plan == null ? storedPid : plan.sourcePid();
            boolean legacyCandidate = type == BusiResourceEnum.PANEL && storedPid == 0
                    && sourceParent != null && sourceParent > 0
                    && ("folder".equals(source.get(nodeType)) || "leaf".equals(source.get(nodeType)));
            if (!Objects.equals(storedPid, sourceParent) && !legacyCandidate) {
                throw visualization ? visualizationMetadataMismatch() : conflict();
            }
            // Verify the registered parent of a legacy dashboard or folder against the unique organization root below.
            if (options.getExpectedSourcePid() != null && !options.getExpectedSourcePid().equals(sourceParent)) throw conflict();
            if (targetId != 0 && (plan == null || !plan.targetOrgRoot())) {
                if (!"folder".equals(query.select(nodeType).from(table)
                        .where(id.eq(targetId), visibleType()).fetchOne())) throw invalid();
            }
            Map<Long, Long> parents = subtree(sourceId, source.get(pid), "folder".equals(source.get(nodeType)));
            if (parents.containsKey(targetId)) throw invalid();
            if (plan != null) {
                verifyEnterpriseTree(sourceId, parents, plan);
                if (visualization && targetId != 0 && !plan.targetOrgRoot()) {
                    verifyVisualizationMetadata(List.of(targetId), plan.targetOrgId(), targetId, null);
                }
            }
            if (plan == null) {
                List<Long> protectedIds = new ArrayList<>(parents.keySet());
                if (targetId != 0) protectedIds.add(targetId);
                QPerBusiResource per = QPerBusiResource.perBusiResource;
                for (int i = 0; i < protectedIds.size(); i += PAGE) {
                    if (query.selectOne().from(per).where(per.rtId.eq(type.getFlag()),
                            per.id.in(chunk(protectedIds, i))).fetchFirst() != null) {
                        throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
                    }
                }
            }
            boolean sameParent = targetId.equals(sourceParent);
            if (plan != null && sameParent != plan.noop()) throw conflict();
            if (sameParent) return;
            if (hasNameConflict(sourceId, targetId, source.get(name), plan)) {
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_resource_name_repeat");
            }
            long movedAt = System.currentTimeMillis();
            var modifiedAt = table.getNumber(type == BusiResourceEnum.DATASET ? "lastUpdateTime" : "updateTime", Long.class);
            var update = query.update(table).set(pid, targetId).set(modifiedAt, movedAt);
            if (type == BusiResourceEnum.DATASOURCE) {
                update.set(table.getNumber("updateBy", Long.class), V3UserUtil.getUid());
            }
            if (update.where(id.eq(sourceId), pid.eq(storedPid)).execute() != 1) throw conflict();
            if (visualization) {
                var draft = QSnapshotDataVisualizationInfo.snapshotDataVisualizationInfo;
                query.update(draft).set(draft.pid, targetId).set(draft.updateTime, movedAt)
                        .where(draft.id.eq(sourceId)).execute();
                if (plan != null && !Objects.equals(plan.sourceOrgId(), plan.targetOrgId())) {
                    for (int i = 0; i < plan.resourceIds().size(); i += PAGE) {
                        List<Long> batch = chunk(plan.resourceIds(), i);
                        query.update(table).set(table.getNumber("orgId", Long.class), plan.targetOrgId())
                                .where(id.in(batch)).execute();
                        query.update(draft).set(draft.orgId, plan.targetOrgId()).where(draft.id.in(batch)).execute();
                    }
                }
            }
            recent.saveOpt(sourceId, switch (type) {
                case PANEL, SCREEN -> OptConstants.OPT_RESOURCE_TYPE.VISUALIZATION;
                case DATASET -> OptConstants.OPT_RESOURCE_TYPE.DATASET;
                default -> OptConstants.OPT_RESOURCE_TYPE.DATASOURCE;
            }, OptConstants.OPT_TYPE.UPDATE);
        }

        private boolean hasNameConflict(Long sourceId, Long targetId, String sourceName, ResourceMovePlan plan) {
            var sameName = pid.eq(targetId).and(name.eq(sourceName)).and(id.ne(sourceId)).and(visibleType());
            if (plan == null || type != BusiResourceEnum.PANEL || targetId != 0) {
                return query.selectOne().from(table).where(sameName).fetchFirst() != null;
            }
            // A physical pid of zero can also denote a dashboard or folder under its own organization root.
            return !allLegacyDashboardNodes(visualizationMetadata().where(sameName).fetch());
        }

        void verifyEnterpriseTree(Long sourceId, Map<Long, Long> parents, ResourceMovePlan plan) {
            if (parents.size() != plan.resourceIds().size() || !parents.keySet().containsAll(plan.resourceIds())) throw conflict();
            QPerBusiResource per = QPerBusiResource.perBusiResource;
            for (int i = 0; i < plan.resourceIds().size(); i += PAGE) {
                List<Long> batch = chunk(plan.resourceIds(), i);
                if (visualization) {
                    verifyVisualizationMetadata(batch, plan.sourceOrgId(), sourceId, plan.sourcePid());
                    continue;
                }
                var edges = query.select(per.id, per.pid).from(per)
                        .where(per.rtId.eq(type.getFlag()), per.id.in(batch)).fetch();
                if (edges.size() != batch.size()) throw conflict();
                for (var edge : edges) {
                    if (!Objects.equals(parents.get(edge.get(per.id)), edge.get(per.pid))) throw conflict();
                }
            }
        }

        private JPAQuery<Tuple> visualizationMetadata() {
            var per = QPerBusiResource.perBusiResource;
            var draft = QSnapshotDataVisualizationInfo.snapshotDataVisualizationInfo;
            var org = table.getNumber("orgId", Long.class);
            return query.select(id, pid, org, nodeType, per.pid, per.orgId, per.orgRoot, per.leaf,
                            draft.id, draft.pid, draft.orgId)
                    .from(table)
                    .leftJoin(per).on(per.id.eq(id), per.rtId.eq(type.getFlag()))
                    .leftJoin(draft).on(draft.id.eq(id));
        }

        void verifyVisualizationMetadata(List<Long> resourceIds, Long expectedOrg, Long endpointId, Long plannedSourcePid) {
            var per = QPerBusiResource.perBusiResource;
            var org = table.getNumber("orgId", Long.class);
            var rows = visualizationMetadata().where(id.in(resourceIds), visibleType(), per.id.isNotNull()).fetch();
            if (rows.size() != resourceIds.size()) throw conflict();
            for (Tuple row : rows) {
                if (!Objects.equals(row.get(org), expectedOrg) || !consistentOwnershipAndDraft(row, expectedOrg)) {
                    throw visualizationMetadataMismatch();
                }
                boolean endpoint = endpointId.equals(row.get(id));
                Long registeredPid = row.get(per.pid);
                if (endpoint && plannedSourcePid != null && !plannedSourcePid.equals(registeredPid)) {
                    throw visualizationMetadataMismatch();
                }
                if (!Objects.equals(row.get(pid), registeredPid)
                        && !(endpoint && allLegacyDashboardNodes(List.of(row)))) {
                    throw visualizationMetadataMismatch();
                }
            }
        }

        private boolean consistentOwnershipAndDraft(Tuple row, Long orgId) {
            var per = QPerBusiResource.perBusiResource;
            var draft = QSnapshotDataVisualizationInfo.snapshotDataVisualizationInfo;
            return Objects.equals(row.get(per.orgId), orgId) && (row.get(draft.id) == null
                    || (Objects.equals(row.get(draft.pid), row.get(pid)) && Objects.equals(row.get(draft.orgId), orgId)));
        }

        private boolean allLegacyDashboardNodes(List<Tuple> rows) {
            var per = QPerBusiResource.perBusiResource;
            var org = table.getNumber("orgId", Long.class);
            var missing = new HashSet<Long>();
            var leaves = new ArrayList<Long>();
            for (Tuple row : rows) {
                Long orgId = row.get(org);
                Long registeredPid = row.get(per.pid);
                if (type != BusiResourceEnum.PANEL || !Long.valueOf(0).equals(row.get(pid))
                        || !Boolean.FALSE.equals(row.get(per.orgRoot)) || orgId == null
                        || registeredPid == null || registeredPid <= 0 || !consistentOwnershipAndDraft(row, orgId)) {
                    return false;
                }
                if ("leaf".equals(row.get(nodeType)) && Boolean.TRUE.equals(row.get(per.leaf))) {
                    leaves.add(row.get(id));
                } else if (!"folder".equals(row.get(nodeType)) || !Boolean.FALSE.equals(row.get(per.leaf))) {
                    return false;
                }
                if (!dashboardRoots.containsKey(orgId)) missing.add(orgId);
            }
            // Neither tree traverses children of leaves. Reject malformed leaves before accepting their parent.
            for (int i = 0; i < leaves.size(); i += PAGE) {
                var batch = chunk(leaves, i);
                if (query.selectOne().from(table).where(pid.in(batch), active()).fetchFirst() != null
                        || query.selectOne().from(per).where(per.pid.in(batch)).fetchFirst() != null) {
                    return false;
                }
            }
            var orgIds = List.copyOf(missing);
            for (int i = 0; i < orgIds.size(); i += PAGE) {
                var roots = query.select(per.orgId, per.id, per.leaf).from(per)
                        .where(per.orgId.in(chunk(orgIds, i)), per.rtId.eq(type.getFlag()), per.orgRoot.isTrue()).fetch();
                for (Tuple root : roots) {
                    Long orgId = root.get(per.orgId);
                    // A duplicate or a malformed root makes this organization ineligible.
                    Long rootId = !dashboardRoots.containsKey(orgId) && Boolean.FALSE.equals(root.get(per.leaf))
                            ? root.get(per.id) : null;
                    dashboardRoots.put(orgId, rootId);
                }
            }
            return rows.stream().allMatch(row -> row.get(per.pid).equals(dashboardRoots.get(row.get(org))));
        }

        Map<Long, Long> subtree(Long sourceId, Long sourcePid, boolean folder) {
            Map<Long, Long> seen = new HashMap<>();
            seen.put(sourceId, sourcePid);
            List<Long> parents = folder ? List.of(sourceId) : List.of();
            while (!parents.isEmpty()) {
                List<Long> next = new ArrayList<>();
                for (int i = 0; i < parents.size(); i += PAGE) {
                    List<Long> parentBatch = chunk(parents, i);
                    Long after = null;
                    while (true) {
                        // Look at all live children before validating type; an inconsistent child must not disappear.
                        var kind = table.getString("type");
                        List<Tuple> page = (visualization ? query.select(id, pid, nodeType, kind) : query.select(id, pid, nodeType)).from(table).where(pid.in(parentBatch),
                                after == null ? null : id.gt(after), active())
                                .orderBy(id.asc()).limit(PAGE).fetch();
                        for (Tuple row : page) {
                            if (visualization && !visualizationType().equals(row.get(kind))) throw conflict();
                            Long child = row.get(id);
                            if (seen.putIfAbsent(child, row.get(pid)) != null) throw conflict();
                            if ("folder".equals(row.get(nodeType))) next.add(child);
                        }
                        if (page.size() < PAGE) break;
                        after = page.getLast().get(id);
                    }
                }
                parents = next;
            }
            return seen;
        }
    }

    private static List<Long> chunk(List<Long> ids, int start) {
        return ids.subList(start, Math.min(start + PAGE, ids.size()));
    }

    private static DEException conflict() {
        return DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
    }

    private static DEException visualizationMetadataMismatch() {
        return DEException.of(ErrorCategory.CONFLICT, "i18n_move_visualization_metadata_mismatch");
    }

    private static DEException invalid() {
        return DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
    }
}
