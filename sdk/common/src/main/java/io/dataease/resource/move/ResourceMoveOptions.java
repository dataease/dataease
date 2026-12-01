package io.dataease.resource.move;

public interface ResourceMoveOptions {
    Boolean getKeepUser();
    Boolean getKeepRole();
    Boolean getCascade();
    Long getExpectedTargetOrgId();
    Long getExpectedSourcePid();
    Long getExpectedSourceOrgId();
}
