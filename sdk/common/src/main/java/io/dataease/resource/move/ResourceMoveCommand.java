package io.dataease.resource.move;

import io.dataease.constant.BusiResourceEnum;

public record ResourceMoveCommand(BusiResourceEnum type, Long id, Long pid, Boolean keepUser,
                                  Boolean keepRole, Boolean cascade, Long expectedTargetOrgId,
                                  Long expectedSourcePid, Long expectedSourceOrgId) {
    public static ResourceMoveCommand of(BusiResourceEnum type, Long id, Long pid, ResourceMoveOptions options) {
        return new ResourceMoveCommand(type, id, pid, options.getKeepUser(), options.getKeepRole(),
                options.getCascade(), options.getExpectedTargetOrgId(), options.getExpectedSourcePid(),
                options.getExpectedSourceOrgId());
    }
}
