package io.dataease.ai.server;

import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiSqlGenerateApi;
import io.dataease.constant.AuthConstant;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.ServletUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AiSqlGenerateServer implements AiSqlGenerateApi {
    private final AiConversationManage manage;

    public AiSqlGenerateServer(AiConversationManage manage) {
        this.manage = manage;
    }

    @Override public Response generate(Request request) {
        if (ServletUtils.isEmbeddedRequest() || ServletUtils.getHead(AuthConstant.EMBEDDED_TOKEN_KEY) != null
                || StringUtils.isNotBlank(ServletUtils.getHead(AuthConstant.LINK_TOKEN_KEY)))
            throw AiErrors.error("forbidden");
        // The gateway exchanges ASK for a user token. Only the identity verified by AuthFilter is used.
        String ask = ServletUtils.getHead(AuthConstant.ASK_TOKEN_KEY);
        if (ask != null && (ask.isBlank() || StringUtils.isBlank(ServletUtils.getToken()) || !LicenseUtil.licenseValid()))
            throw AiErrors.error("forbidden");
        return manage.generateSql(request);
    }
}
