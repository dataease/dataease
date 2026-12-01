package io.dataease.resource;

import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.move.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Consumer;

@Service
public class LocalResourceMoveCoordinator implements ResourceMoveCoordinator {
    private final ResourceMoveGuard guard;
    private final ObjectProvider<ResourceMovePermissionProvider> providers;

    public LocalResourceMoveCoordinator(ResourceMoveGuard guard, ObjectProvider<ResourceMovePermissionProvider> providers) {
        this.guard = guard;
        this.providers = providers;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void execute(ResourceMoveCommand command, Consumer<ResourceMovePlan> businessMove) {
        if (command == null || command.type() == null || command.id() == null || command.id() <= 0
                || command.pid() == null || command.pid() < 0) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        Long actor = V3UserUtil.getUid();
        if (actor == null || actor <= 0 || V3UserUtil.getLink() != null) {
            throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        guard.lock();
        if (!LicenseUtil.licenseValid()) {
            businessMove.accept(null);
            return;
        }
        ResourceMovePermissionProvider provider = providers.getIfAvailable();
        if (provider == null) {
            throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        ResourceMovePlan plan = java.util.Objects.requireNonNull(ResourcePermissionScope.fresh(() -> provider.prepare(command)));
        businessMove.accept(plan);
        if (!plan.noop()) {
            provider.apply(command, plan);
            guard.markChanged();
        }
    }
}
