package io.dataease.ai.server;

import io.dataease.ai.audit.AiAuditManage;

import io.dataease.api.ai.audit.AiAuditApi;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AiAuditServer implements AiAuditApi {
    private final AiAuditManage audit;
    public AiAuditServer(AiAuditManage audit) { this.audit = audit; }
    @Override
    public Page list(Search search) { return audit.list(search); }
    @Override
    public List<Summary> lookup(String number) { return audit.lookup(number); }
    @Override
    public Summary summary(String executionId) { return audit.summary(executionId); }
    @Override
    public EntryPage entries(String executionId, EntrySearch search) { return audit.entries(executionId, search); }
    @Override
    public EntryEvidence evidence(String executionId, long entryId) { return audit.evidence(executionId, entryId); }
    @Override
    public Detail get(String executionId) { return audit.get(executionId); }
}
