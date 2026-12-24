package io.dataease.visualization.manage;

import io.dataease.dao.auto.entity.CoreChartView;
import io.dataease.utils.IDUtils;
import io.dataease.visualization.dao.auto.entity.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 一次资源复制中的 ID 映射。数据集字段和指向其他资源的引用沿用原 ID。 */
final class VisualizationCopyIds {
    private final long sourceId;
    private final long targetId;
    private final Map<Long, Long> views = new HashMap<>();
    private final Map<String, String> viewRefs = new HashMap<>();
    private final Map<Long, Long> linkages = new HashMap<>();
    private final Map<Long, Long> jumps = new HashMap<>();
    private final Map<Long, Long> jumpInfos = new HashMap<>();
    private final Set<Long> selfJumpInfos = new HashSet<>();
    private final Map<String, String> params = new HashMap<>();
    private final Map<String, String> paramInfos = new HashMap<>();

    VisualizationCopyIds(long sourceId, long targetId, Set<Long> viewIds) {
        this.sourceId = sourceId;
        this.targetId = targetId;
        for (Long oldId : viewIds) {
            Long newId = IDUtils.snowID();
            views.put(oldId, newId);
            viewRefs.put(oldId.toString(), newId.toString());
        }
    }

    Map<Long, Long> viewIds() {
        return views;
    }

    boolean remap(CoreChartView row) {
        row.setCopyFrom(row.getId());
        row.setCopyId(targetId);
        row.setId(views.get(row.getId()));
        row.setSceneId(targetId);
        return true;
    }

    boolean remap(VisualizationLinkage row) {
        Long sourceView = views.get(row.getSourceViewId());
        Long targetView = views.get(row.getTargetViewId());
        if (sourceView == null || targetView == null) return false;
        row.setCopyFrom(row.getId());
        row.setCopyId(targetId);
        row.setId(IDUtils.snowID());
        linkages.put(row.getCopyFrom(), row.getId());
        row.setDvId(targetId);
        row.setSourceViewId(sourceView);
        row.setTargetViewId(targetView);
        return true;
    }

    boolean remap(VisualizationLinkageField row) {
        Long linkageId = linkages.get(row.getLinkageId());
        if (linkageId == null) return false;
        row.setCopyFrom(row.getId());
        row.setCopyId(targetId);
        row.setId(IDUtils.snowID());
        row.setLinkageId(linkageId);
        return true;
    }

    boolean remap(VisualizationLinkJump row) {
        Long sourceView = views.get(row.getSourceViewId());
        if (sourceView == null) return false;
        row.setCopyFrom(row.getId());
        row.setCopyId(targetId);
        row.setId(IDUtils.snowID());
        jumps.put(row.getCopyFrom(), row.getId());
        row.setSourceDvId(targetId);
        row.setSourceViewId(sourceView);
        return true;
    }

    boolean remap(VisualizationLinkJumpInfo row) {
        Long jumpId = jumps.get(row.getLinkJumpId());
        if (jumpId == null) return false;
        if ("inner".equals(row.getLinkType()) && Objects.equals(row.getTargetDvId(), sourceId)) {
            selfJumpInfos.add(row.getId());
            row.setTargetDvId(targetId);
        }
        row.setCopyFrom(row.getId());
        row.setCopyId(targetId);
        row.setId(IDUtils.snowID());
        jumpInfos.put(row.getCopyFrom(), row.getId());
        row.setLinkJumpId(jumpId);
        return true;
    }

    boolean remap(VisualizationLinkJumpTargetViewInfo row) {
        Long infoId = jumpInfos.get(row.getLinkJumpInfoId());
        if (infoId == null) return false;
        if (selfJumpInfos.contains(row.getLinkJumpInfoId())) {
            Map<String, String> targetRefs = "outerParams".equals(row.getTargetType()) ? paramInfos : viewRefs;
            row.setTargetViewId(targetRefs.getOrDefault(row.getTargetViewId(), row.getTargetViewId()));
        }
        row.setCopyFrom(row.getTargetId());
        row.setCopyId(targetId);
        row.setTargetId(IDUtils.snowID());
        row.setLinkJumpInfoId(infoId);
        return true;
    }

    boolean remap(VisualizationOuterParams row) {
        row.setCopyFrom(row.getParamsId());
        row.setCopyId(Long.toString(targetId));
        row.setParamsId(IDUtils.snowID().toString());
        params.put(row.getCopyFrom(), row.getParamsId());
        row.setVisualizationId(Long.toString(targetId));
        return true;
    }

    boolean remap(VisualizationOuterParamsInfo row) {
        row.setCopyFrom(row.getParamsInfoId());
        row.setCopyId(Long.toString(targetId));
        row.setParamsInfoId(IDUtils.snowID().toString());
        paramInfos.put(row.getCopyFrom(), row.getParamsInfoId());
        row.setParamsId(params.get(row.getParamsId()));
        return true;
    }

    boolean remap(VisualizationOuterParamsTargetViewInfo row) {
        // 过滤组件绑定的 targetDsId 是 VQuery ID，targetViewId 是该组件内的条件项 ID。
        if ("empty".equals(row.getTargetFieldId())) {
            row.setTargetDsId(viewRefs.getOrDefault(row.getTargetDsId(), row.getTargetDsId()));
        } else {
            String viewId = viewRefs.get(row.getTargetViewId());
            if (viewId == null) return false;
            row.setTargetViewId(viewId);
        }
        row.setCopyFrom(row.getTargetId());
        row.setCopyId(Long.toString(targetId));
        row.setTargetId(IDUtils.snowID().toString());
        row.setParamsInfoId(paramInfos.get(row.getParamsInfoId()));
        return true;
    }
}
