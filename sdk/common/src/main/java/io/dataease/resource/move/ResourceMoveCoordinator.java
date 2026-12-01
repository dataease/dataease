package io.dataease.resource.move;

import java.util.function.Consumer;

public interface ResourceMoveCoordinator {
    void execute(ResourceMoveCommand command, Consumer<ResourceMovePlan> businessMove);
}
