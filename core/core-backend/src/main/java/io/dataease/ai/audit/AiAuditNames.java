package io.dataease.ai.audit;

import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.permissions.org.api.OrgApi;
import io.dataease.api.permissions.org.vo.MountedVO;
import io.dataease.api.permissions.user.api.UserApi;
import io.dataease.i18n.Translator;
import io.dataease.model.KeywordRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolves current names for IDs already selected from authorized, retained audit rows. */
@Component
public class AiAuditNames {
    private static final int USER_BATCH = 500;
    record Actor(String name, String account) { }
    private final ObjectProvider<UserApi> users;
    private final ObjectProvider<OrgApi> organizations;
    private final ObjectProvider<AiDatasourceTools> datasourceTools;

    public AiAuditNames(ObjectProvider<UserApi> users, ObjectProvider<OrgApi> organizations,
            ObjectProvider<AiDatasourceTools> datasourceTools) {
        this.users = users;
        this.organizations = organizations;
        this.datasourceTools = datasourceTools;
    }

    Map<Long, Actor> actors(AiAccess.Identity identity, Set<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        if (!identity.deployment().organizations()) {
            return ids.contains(1L) ? Map.of(1L, new Actor(Translator.get("i18n_sys_admin"), "admin")) : Map.of();
        }

        var api = users.getIfAvailable();
        if (api == null) return Map.of();
        var result = new HashMap<Long, Actor>();
        var actorIds = List.copyOf(ids);
        // Audit scope already limits the actor IDs. Look up only these current records.
        for (int i = 0; i < actorIds.size(); i += USER_BATCH) {
            var batch = actorIds.subList(i, Math.min(i + USER_BATCH, actorIds.size()));
            for (var actor : api.listUserInfosByIds(batch)) {
                if (actor.get("id") instanceof Long id && batch.contains(id)) {
                    var name = name(actor.get("name"));
                    result.put(id, new Actor("i18n_sys_admin".equals(name) ? Translator.get(name) : name,
                            name(actor.get("account"))));
                }
            }
        }
        return result;
    }

    Map<Long, String> organizations(AiAccess.Identity identity, Set<Long> ids) {
        if (!identity.deployment().organizations() || ids.isEmpty()) return Map.of();
        var api = organizations.getIfAvailable();
        if (api == null) return Map.of();
        var result = new HashMap<Long, String>();
        collect(api.mounted(new KeywordRequest()), ids, result);
        return result;
    }

    private void collect(List<MountedVO> nodes, Set<Long> ids, Map<Long, String> result) {
        if (nodes == null) return;
        for (var node : nodes) {
            if (ids.contains(node.getId()) && name(node.getName()) != null) result.put(node.getId(), node.getName());
            collect(node.getChildren(), ids, result);
        }
    }

    // The resource tree and READ checks own their version-checked transactions.
    // Suspend the audit snapshot, which can use a database's REPEATABLE_READ default.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Map<String, String> resources(Set<String> ids) {
        var tools = datasourceTools.getIfAvailable();
        return tools == null ? Map.of() : tools.readableNames(ids);
    }

    private static String name(Object value) {
        return value instanceof String name && !name.isBlank() ? name : null;
    }
}
