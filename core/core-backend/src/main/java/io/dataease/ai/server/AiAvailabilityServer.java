package io.dataease.ai.server;

import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;

import io.dataease.api.ai.conversation.AiAvailabilityApi;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AiAvailabilityServer implements AiAvailabilityApi {
    private final AiAccess access;
    private final AiRuntimeManage runtime;
    public AiAvailabilityServer(AiAccess access, AiRuntimeManage runtime) { this.access = access; this.runtime = runtime; }
    public Availability availability() {
        try {
            return new Availability(true, runtime.usageRevision(access.capture()), null);
        } catch (AiErrors.Failure unavailable) {
            String reason = switch (unavailable.safeCode()) {
                case "disabled", "organization_disabled" -> unavailable.safeCode();
                default -> null;
            };
            return new Availability(false, null, reason);
        }
    }
}
