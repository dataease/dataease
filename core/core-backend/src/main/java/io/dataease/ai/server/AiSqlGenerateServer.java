package io.dataease.ai.server;

import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiSqlGenerateApi;
import io.dataease.constant.AuthConstant;
import io.dataease.utils.ServletUtils;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AiSqlGenerateServer implements AiSqlGenerateApi {
    private final AiConversationManage manage;

    public AiSqlGenerateServer(AiConversationManage manage) {
        this.manage = manage;
    }

    @Override public Response generate(Request request) {
        if (ServletUtils.isEmbeddedRequest() || ServletUtils.getHead(AuthConstant.EMBEDDED_TOKEN_KEY) != null
                || ServletUtils.getHead(AuthConstant.ASK_TOKEN_KEY) != null)
            throw AiErrors.error("forbidden");
        return manage.generateSql(request);
    }
}
