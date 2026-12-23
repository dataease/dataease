package io.dataease.resource.move;

import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.license.utils.LicenseUtil;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Rechecks an existing resource before its owner writes it under the structure lock. */
@Component
public class LockedResourceManageCheck {
    public interface Provider {
        void check(Long id, BusiResourceEnum type, boolean organizationRoot);
    }

    private final ResourceMoveGuard guard;
    private final PerBusiResourceRepository resources;
    private final ObjectProvider<Provider> providers;

    public LockedResourceManageCheck(ResourceMoveGuard guard, PerBusiResourceRepository resources,
                                     ObjectProvider<Provider> providers) {
        this.guard = guard;
        this.resources = resources;
        this.providers = providers;
    }

    public void check(Long id, BusiResourceEnum type, boolean organizationRoot) {
        if (!guard.held() || id == null || id <= 0) throw denied();
        if (LicenseUtil.licenseValid()) {
            var provider = providers.getIfAvailable();
            if (provider == null) throw denied();
            provider.check(id, type, organizationRoot);
        } else if (organizationRoot || resources.existsById(id)) {
            throw denied();
        }
    }

    private static DEException denied() {
        return DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
    }
}
