package io.dataease.ai.configuration;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.utils.SensitiveConfigurationProvider;
import org.springframework.stereotype.Component;

@Component
public class AiSensitiveConfigurationProvider implements SensitiveConfigurationProvider {
    private final AiConfigurationManage configuration;
    private final AiAccess access;
    private final AiSecrets secrets;

    public AiSensitiveConfigurationProvider(AiConfigurationManage configuration, AiAccess access, AiSecrets secrets) {
        this.configuration = configuration;
        this.access = access;
        this.secrets = secrets;
    }

    @Override
    public String resourceKind() {
        return "AI_MODEL";
    }

    @Override
    public String loadAuthorized(String resourceId) {
        AiAccess.Identity identity = access.configurationIdentity();
        long id;
        try {
            id = Long.parseLong(resourceId);
        } catch (NumberFormatException e) {
            throw AiErrors.error("forbidden");
        }
        if (id <= 0) throw AiErrors.error("forbidden");
        var model = configuration.live(id);
        String value = secrets.decrypt(model.getKeyEnvelope(), model.getId());
        access.verify(identity, true);
        return JsonNodeFactory.instance.objectNode().put("apiKey", value).toString();
    }
}
