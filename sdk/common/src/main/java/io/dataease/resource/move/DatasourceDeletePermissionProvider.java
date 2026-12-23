package io.dataease.resource.move;

import java.util.List;
import java.util.function.Consumer;

/** Local permission provider for a public datasource deletion in the caller's metadata transaction. */
public interface DatasourceDeletePermissionProvider {
    record Node(Long id, Long pid, boolean folder, boolean organizationRoot) { }

    void delete(Long id, boolean organizationRoot, Consumer<List<Node>> deleteBusiness);
}
