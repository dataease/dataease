package io.dataease.ai.server;

import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiConversationApi;
import io.dataease.api.ai.conversation.AiConversationDtos.*;
import io.dataease.utils.ServletUtils;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.function.Supplier;

@RestController
public class AiConversationServer implements AiConversationApi {
    private final AiConversationManage manage;
    public AiConversationServer(AiConversationManage manage) { this.manage = manage; }
    public List<Resource> resources() { return manage.resources(); }
    public Session open(Open request) { return withAudit(null, null, () -> manage.open(request)); }
    public void status(String id, String editorId) {
        ServletUtils.response().setHeader("Cache-Control", "no-store");
        withAudit(id, null, () -> { manage.status(id, editorId); return null; });
    }
    public Execution invoke(String capability, Invoke request) { return withAudit(null, null, () -> manage.invoke(capability, request)); }
    public Answer turn(String id, Turn request) { return withAudit(id, null, () -> manage.turn(id, request)); }
    public Execution start(String id, Turn request) { return withAudit(id, null, () -> manage.start(id, request)); }
    public Execution retry(String id, String execution, Retry request) { return withAudit(id, null, () -> manage.retry(id, execution, request)); }
    public Events events(String id, String execution, long after) { return withAudit(id, execution, true, () -> manage.events(id, execution, after)); }
    public Tool toolDetail(String id, String execution, long sequence) { return withAudit(id, execution, () -> manage.toolDetail(id, execution, sequence)); }
    public Events stop(String id, String execution) { return withAudit(id, execution, () -> manage.stop(id, execution)); }
    public Result checkApplication(String id, String execution, Application request) { return withAudit(id, execution, () -> manage.checkApplication(id, execution, request)); }
    public void cancelOpening(String openKey) { manage.cancelOpening(openKey); }
    public void close(String id, boolean userInitiated) { manage.close(id, userInitiated); }

    private <T> T withAudit(String sessionId, String executionId, Supplier<T> operation) {
        return withAudit(sessionId, executionId, false, operation);
    }

    private <T> T withAudit(String sessionId, String executionId, boolean progressRead, Supplier<T> operation) {
        try {
            return operation.get();
        } catch (RuntimeException failure) {
            var response = ServletUtils.response();
            if (response != null) {
                String reason = manage.recordRequestFailure(sessionId, executionId, failure, progressRead);
                if (reason != null) response.setHeader("X-DE-AI-Audit-Request", "1");
                if ("session_invalidated".equals(reason)) {
                    var invalidated = AiErrors.error(reason);
                    invalidated.initCause(failure);
                    throw invalidated;
                }
            }
            throw failure;
        }
    }
}
