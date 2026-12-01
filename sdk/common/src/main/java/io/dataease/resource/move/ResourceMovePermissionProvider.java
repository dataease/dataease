package io.dataease.resource.move;

public interface ResourceMovePermissionProvider {
    ResourceMovePlan prepare(ResourceMoveCommand request);
    void apply(ResourceMoveCommand request, ResourceMovePlan plan);
}
