package io.dataease.resource;

import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dao.auto.entity.CoreDatasetGroup;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.CommunityUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component
public class RootFolderCreatePermissionManage {

    @Resource
    private JPAQueryFactory queryFactory;

    // Compatibility facade: enterprise destination rules live in the permission provider.
    public void check(Long pid, BusiResourceEnum resourceType) {
        if (pid != null && pid < 0) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        Long uid = V3UserUtil.getUid();
        if (uid == null || V3UserUtil.getLink() != null) {
            throw denied();
        }
        if (!LicenseUtil.licenseValid()) {
            checkCommunityDirectory(pid, resourceType);
            return;
        }
        InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
        if (auth == null) throw denied();
        auth.checkWriteDestination(new BusiPerCheckDTO(pid == null ? 0L : pid,
                resourceType, AuthEnum.MANAGE));
    }

    private void checkCommunityDirectory(Long pid, BusiResourceEnum type) {
        if (type == null) throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        PathBuilder<?> folder = new PathBuilder<>(switch (type) {
            case PANEL, SCREEN -> DataVisualizationInfo.class;
            case DATASET -> CoreDatasetGroup.class;
            case DATASOURCE -> CoreDatasource.class;
            default -> throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }, "communityDestination");
        if (pid == null || pid == 0L) return;
        var valid = folder.getNumber("id", Long.class).eq(pid)
                .and(folder.getString(type == BusiResourceEnum.DATASOURCE ? "type" : "nodeType").eq("folder"))
                .and(CommunityUtils.buildNotExistsCondition(folder, type.getFlag()));
        if (type == BusiResourceEnum.PANEL || type == BusiResourceEnum.SCREEN) {
            valid = valid.and(folder.getString("type").eq(type == BusiResourceEnum.PANEL ? "dashboard" : "dataV"))
                    .and(folder.getBoolean("deleteFlag").isNull().or(folder.getBoolean("deleteFlag").isFalse()));
        }
        if (queryFactory.selectOne().from(folder).where(valid).fetchFirst() == null) throw denied();
    }

    private DEException denied() {
        return DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
    }
}
