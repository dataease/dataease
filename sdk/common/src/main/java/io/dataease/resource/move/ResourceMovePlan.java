package io.dataease.resource.move;

import java.util.List;

/** Server-side plan for a single local transaction. */
public record ResourceMovePlan(Long sourcePid, Long sourceOrgId, Long targetOrgId,
                               List<Long> resourceIds, boolean noop, boolean targetOrgRoot) {
    public ResourceMovePlan {
        resourceIds = List.copyOf(resourceIds);
    }
}
