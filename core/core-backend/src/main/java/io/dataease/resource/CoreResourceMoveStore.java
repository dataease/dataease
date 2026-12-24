package io.dataease.resource;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.core.types.dsl.StringPath;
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
            if (plan != null && !Objects.equals(source.get(pid), plan.sourcePid())) {
                throw visualization ? visualizationMetadataMismatch() : conflict();
            }
            if (options.getExpectedSourcePid() != null && !options.getExpectedSourcePid().equals(source.get(pid))) throw conflict();
            if (targetId != 0 && (plan == null || !plan.targetOrgRoot())) {
                if (!"folder".equals(query.select(nodeType).from(table)
                        .where(id.eq(targetId), visibleType()).fetchOne())) throw invalid();
            }
            Map<Long, Long> parents = subtree(sourceId, source.get(pid), "folder".equals(source.get(nodeType)));
            if (parents.containsKey(targetId)) throw invalid();
            if (plan != null) {
                verifyEnterpriseTree(parents, plan);
                if (visualization && targetId != 0 && !plan.targetOrgRoot()) {
                    verifyVisualizationMetadata(List.of(targetId), plan.targetOrgId());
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
            boolean sameParent = targetId.equals(source.get(pid));
            if (plan != null && sameParent != plan.noop()) throw conflict();
            if (sameParent) return;
            if (query.selectOne().from(table).where(pid.eq(targetId), name.eq(source.get(name)),
                    id.ne(sourceId), visibleType()).fetchFirst() != null) {
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_resource_name_repeat");
            }
            long movedAt = System.currentTimeMillis();
            var modifiedAt = table.getNumber(type == BusiResourceEnum.DATASET ? "lastUpdateTime" : "updateTime", Long.class);
            var update = query.update(table).set(pid, targetId).set(modifiedAt, movedAt);
            if (type == BusiResourceEnum.DATASOURCE) {
                update.set(table.getNumber("updateBy", Long.class), V3UserUtil.getUid());
            }
            if (update.where(id.eq(sourceId), pid.eq(source.get(pid))).execute() != 1) throw conflict();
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

        void verifyEnterpriseTree(Map<Long, Long> parents, ResourceMovePlan plan) {
            if (parents.size() != plan.resourceIds().size() || !parents.keySet().containsAll(plan.resourceIds())) throw conflict();
            QPerBusiResource per = QPerBusiResource.perBusiResource;
            for (int i = 0; i < plan.resourceIds().size(); i += PAGE) {
                List<Long> batch = chunk(plan.resourceIds(), i);
                if (visualization) {
                    verifyVisualizationMetadata(batch, plan.sourceOrgId());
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

        void verifyVisualizationMetadata(List<Long> resourceIds, Long expectedOrg) {
            var per = QPerBusiResource.perBusiResource;
            var draft = QSnapshotDataVisualizationInfo.snapshotDataVisualizationInfo;
            var org = table.getNumber("orgId", Long.class);
            var rows = query.select(pid, org, per.pid, per.orgId, draft.id, draft.pid, draft.orgId)
                    .from(table)
                    .join(per).on(per.id.eq(id), per.rtId.eq(type.getFlag()))
                    .leftJoin(draft).on(draft.id.eq(id))
                    .where(id.in(resourceIds), visibleType()).fetch();
            if (rows.size() != resourceIds.size()) throw conflict();
            for (Tuple row : rows) {
                if (!Objects.equals(row.get(pid), row.get(per.pid))
                        || !Objects.equals(row.get(org), expectedOrg)
                        || !Objects.equals(row.get(per.orgId), expectedOrg)) {
                    throw visualizationMetadataMismatch();
                }
                if (row.get(draft.id) != null && (!Objects.equals(row.get(draft.pid), row.get(pid))
                        || !Objects.equals(row.get(draft.orgId), expectedOrg))) {
                    throw visualizationMetadataMismatch();
                }
            }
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
