package io.dataease.visualization.manage;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.commons.constants.DataVisualizationConstants;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.QDataVisualizationInfo;
import io.dataease.dao.auto.entity.QPerBusiResource;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.system.manage.CorePermissionManage;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.HashSet;

@Component
public class VisualizationPathManage {

    @Resource
    private ChartViewManege chartViewManege;
    @Resource
    private JPAQueryFactory queryFactory;
    @Resource
    private CorePermissionManage corePermissionManage;

    public String getAbsPath(Long id) {
        if (id == null) {
            return null;
        }
        ChartViewDTO view = chartViewManege.findChartViewAround(id.toString());
        if (view == null) {
            return null;
        }
        // 正式图表和快照的 sceneId 都指向所属画布，pid 只用于沿画布目录向上查找。
        String title = view.getTitle();
        Long sceneId = view.getSceneId();
        if (sceneId == null || sceneId <= 0 || StringUtils.isBlank(title)
                || V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            return title;
        }

        var dv = QDataVisualizationInfo.dataVisualizationInfo;
        var visible = dv.deleteFlag.isFalse().or(dv.deleteFlag.isNull());
        boolean enterprise = LicenseUtil.licenseValid();
        if (!enterprise) {
            if (V3UserUtil.getProxy().isProxy()) {
                return title;
            }
            // 社区版历史目录的 orgId 可能不同，按资源树规则排除已登记的企业资源。
            var registered = QPerBusiResource.perBusiResource;
            visible = visible.and(JPAExpressions.selectOne().from(registered)
                    .where(registered.id.eq(dv.id)).notExists());
        }
        // 列表展示只需目录信息，避免加载完整的画布配置和组件数据。
        var scene = queryFactory.select(dv.name, dv.pid, dv.type, dv.orgId)
                .from(dv)
                .where(dv.id.eq(sceneId), dv.nodeType.eq(DataVisualizationConstants.NODE_TYPE.LEAF),
                        dv.type.in("dashboard", "dataV"), visible)
                .fetchOne();
        if (scene == null || StringUtils.isBlank(scene.get(dv.name))) {
            return title;
        }
        if (enterprise) {
            BusiResourceEnum resource = "dashboard".equals(scene.get(dv.type))
                    ? BusiResourceEnum.PANEL : BusiResourceEnum.SCREEN;
            if (!corePermissionManage.checkAuth(new BusiPerCheckDTO(sceneId, resource, AuthEnum.READ))) {
                return title;
            }
            Long orgId = scene.get(dv.orgId);
            visible = visible.and(orgId == null ? dv.orgId.isNull() : dv.orgId.eq(orgId));
        }

        return buildPath(view, scene, visible);
    }

    private String buildPath(ChartViewDTO view, Tuple scene, BooleanExpression visible) {
        var dv = QDataVisualizationInfo.dataVisualizationInfo;
        var names = new ArrayDeque<String>();
        names.add(scene.get(dv.name));
        names.add(view.getTitle());
        var visited = new HashSet<Long>();
        visited.add(view.getSceneId());
        Long pid = scene.get(dv.pid);
        while (pid != null && pid > 0) {
            if (!visited.add(pid)) {
                return view.getTitle();
            }
            var folder = queryFactory.select(dv.name, dv.pid)
                    .from(dv)
                    .where(dv.id.eq(pid), dv.nodeType.eq(DataVisualizationConstants.NODE_TYPE.FOLDER),
                            dv.type.eq(scene.get(dv.type)), visible)
                    .fetchOne();
            // 工作空间根节点可能只存在于权限树中。
            if (folder == null || StringUtils.isBlank(folder.get(dv.name))) {
                break;
            }
            names.addFirst(folder.get(dv.name));
            if (pid.equals(folder.get(dv.pid))) {
                break;
            }
            pid = folder.get(dv.pid);
        }
        return String.join("/", names);
    }
}
