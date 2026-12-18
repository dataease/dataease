package io.dataease.ai.audit;

import io.dataease.ai.dao.entity.CoreAiAuditDraft;
import io.dataease.ai.security.identity.AiAccess;
import jakarta.persistence.EntityManager;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AiAuditDrafts {
    private final EntityManager em;
    private final AiAccess access;

    public AiAuditDrafts(EntityManager em, AiAccess access) {
        this.em = em;
        this.access = access;
    }

    public static String key(AiAccess.Identity owner, UUID draftId) {
        return DigestUtils.sha256Hex(owner.deployment().mode() + ":" + owner.actor() + ":" + owner.organization()
                + ":" + owner.proxy() + ":" + draftId);
    }

    static boolean isDraft(String ref) {
        // The only other representation is a decimal dataset ID.
        return ref.length() == 64;
    }

    /** Called under the dataset creation lock, in the same transaction as the first save. */
    public void bind(UUID draftId, Long datasetId) {
        var key = key(access.capture(), draftId);
        if (em.find(CoreAiAuditDraft.class, key) != null) return;
        var link = new CoreAiAuditDraft();
        link.setDraftKey(key);
        link.setDatasetId(datasetId);
        link.setCreatedAt(System.currentTimeMillis());
        em.persist(link);
    }
}
