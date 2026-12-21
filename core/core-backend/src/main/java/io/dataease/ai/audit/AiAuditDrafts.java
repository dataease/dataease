package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditDraft;
import io.dataease.ai.security.identity.AiAccess;
import jakarta.persistence.EntityManager;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Component
public class AiAuditDrafts {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AiAuditDrafts.class);
    private final EntityManager em;
    private final AiAccess access;
    private final TransactionTemplate tx;

    public AiAuditDrafts(EntityManager em, AiAccess access, PlatformTransactionManager manager) {
        this.em = em;
        this.access = access;
        tx = new TransactionTemplate(manager);
        tx.setTimeout(2);
    }

    public static String key(AiAccess.Identity owner, UUID draftId) {
        return DigestUtils.sha256Hex(owner.deployment().mode() + ":" + owner.actor() + ":" + owner.organization()
                + ":" + owner.proxy() + ":" + draftId);
    }

    static boolean isDraft(String ref) {
        // The only other representation is a decimal dataset ID.
        return ref.length() == 64;
    }

    public void bindAfterSave(String draftId, Long datasetId) {
        try {
            UUID draft = UUID.fromString(draftId);
            tx.executeWithoutResult(status -> bind(draft, datasetId));
        } catch (RuntimeException failure) {
            // Even a failure at audit commit must not turn a successful save into a failed request.
            LOG.warn("Could not link saved dataset to AI audit draft ({})", failure.getClass().getSimpleName());
        }
    }

    private void bind(UUID draftId, Long datasetId) {
        var key = key(access.capture(), draftId);
        if (em.find(CoreAiAuditDraft.class, key) != null) return;
        var link = new CoreAiAuditDraft();
        link.setDraftKey(key);
        link.setDatasetId(datasetId);
        link.setCreatedAt(System.currentTimeMillis());
        em.persist(link);
    }
}
