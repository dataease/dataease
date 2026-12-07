package io.dataease.listener.sql;

import io.dataease.ai.dao.entity.CoreAiDraftReceipt;
import io.dataease.initSql.Version;
import org.springframework.stereotype.Component;

@Component
public class AiDraftReceiptInit implements CoreSqlBlock {
    private final AiConfigurationInit schema;

    public AiDraftReceiptInit(AiConfigurationInit schema) {
        this.schema = schema;
    }

    @Override
    public Version getVersion() {
        return new Version("2.67");
    }

    @Override
    public void execute() {
        schema.create(CoreAiDraftReceipt.class);
    }
}
