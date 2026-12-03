package io.dataease.share.manage;

import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.license.manage.F2CLicManage;
import io.dataease.license.utils.CommunityIdentityPolicy;
import io.dataease.permission.template.V3AuthTemplate;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.result.ResultCode;
import io.dataease.resource.move.ResourcePermissionRead;
import io.dataease.share.dao.auto.entity.XpackShare;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository;
import io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository.ShareResource;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class ShareAuthorizationManage {
    @Resource
    private DataVisualizationInfoRepository visualizations;
    @Resource
    private PerBusiResourceRepository resources;

    @Resource
    private ResourcePermissionRead permissionRead;

    /** Management operations require a login identity, never a public-link identity. */
    public Long requireManage(Long resourceId) {
        return permissionRead.consistent(() -> checkManage(resourceId));
    }

    private Long checkManage(Long resourceId) {
        if (V3UserUtil.getLink() != null || V3UserUtil.getUid() == null) deny();
        if (!LicenseUtil.licenseValid() && V3UserUtil.getProxy().isProxy()) deny();
        ShareResource resource = resource(resourceId);
        Long oid = checkSubject(resource, V3UserUtil.getUid());
        // Management must additionally respect an administrator's active proxy scope.
        if (V3UserUtil.getProxy().isProxy()) {
            InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
            if (auth == null) deny();
            auth.checkAuth(request(resource));
        }
        return oid;
    }

    /** Recheck the stored creator, without changing the caller's authentication context. */
    public Long requireValidShare(XpackShare share) {
        if (LicenseUtil.get() != null) return permissionRead.consistent(() -> checkShare(share));
        // Link tokens are verified before LicenseFilter; resolve only their authorization scope.
        F2CLicManage source = CommonBeanFactory.getBean(F2CLicManage.class);
        if (source == null) return permissionRead.consistent(() -> checkShare(share));
        try {
            LicenseUtil.set(source.validate());
            CommunityIdentityPolicy.requireKnownLicense(LicenseUtil.get());
            return permissionRead.consistent(() -> checkShare(share));
        } finally {
            LicenseUtil.set(null);
        }
    }

    private Long checkShare(XpackShare share) {
        if (share == null || share.getCreator() == null) deny();
        ShareResource resource = resource(share.getResourceId());
        int type = "dashboard".equals(resource.getType()) ? 1 : 2;
        if (!Objects.equals(share.getType(), type)) deny();
        Long oid = checkSubject(resource, share.getCreator());
        // Legacy links have no organization binding; they still require current owner authorization.
        if (share.getOid() != null && !Objects.equals(share.getOid(), oid)) deny();
        return oid;
    }

    private ShareResource resource(Long id) {
        if (id == null || id <= 0) deny();
        ShareResource resource = visualizations.shareResource(id).orElse(null);
        if (resource == null || Boolean.TRUE.equals(resource.getDeleteFlag())
                || !"leaf".equals(resource.getNodeType())
                || !("dashboard".equals(resource.getType()) || "dataV".equals(resource.getType()))) deny();
        return resource;
    }

    private Long checkSubject(ShareResource resource, Long uid) {
        var registration = resources.shareRegistration(resource.getId()).orElse(null);
        boolean licensed = LicenseUtil.licenseValid();
        // Community sharing belongs only to the built-in admin and unregistered resources.
        // Enterprise links must stop working when their license is no longer valid.
        if (!licensed && (!Objects.equals(uid, 1L) || registration != null)) deny();
        BusiPerCheckDTO request = request(resource);
        if (registration != null && (!Objects.equals(registration.getRtId(), request.getBusiEnum().getFlag())
                || !Boolean.TRUE.equals(registration.getLeaf()))) deny();
        // getUser(uid) applies the caller's link/proxy organization to the returned user object.
        // Query the provider directly so an anonymous/other user's request cannot mutate owner context.
        V3AuthTemplate users = io.dataease.license.utils.CommonBeanFactory.getBean(V3AuthTemplate.class);
        if (users != null) {
            var user = users.getUserInfo(uid);
            if (user == null || !Boolean.TRUE.equals(user.getEnable())) deny();
        } else {
            // Only the actual single-user substitute mode may omit an enterprise permission service.
            if (licensed || !Objects.equals(uid, 1L) || registration != null
                    || CommonBeanFactory.getBean("substituleLoginServer") == null
                    || CommonBeanFactory.getBean("loginServer") != null
                    || CommonBeanFactory.getBean(InteractiveAuthApi.class) != null) deny();
        }
        if (!licensed) return resource.getOrgId();
        InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
        if (auth == null) deny();
        auth.checkShareAuth(uid, request);
        return registration == null ? resource.getOrgId() : registration.getOrgId();
    }

    private BusiPerCheckDTO request(ShareResource resource) {
        return new BusiPerCheckDTO(resource.getId(), "dashboard".equals(resource.getType())
                ? BusiResourceEnum.PANEL : BusiResourceEnum.SCREEN, AuthEnum.MANAGE);
    }

    private void deny() {
        DEException.throwException(ResultCode.PERMISSION_NO_ACCESS.code(), Translator.get("i18n_share_operation_denied"));
    }
}
