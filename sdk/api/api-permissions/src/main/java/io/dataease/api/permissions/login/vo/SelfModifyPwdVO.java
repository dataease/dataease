package io.dataease.api.permissions.login.vo;

import lombok.Data;

/** This credential is not a login token. */
@Data
public class SelfModifyPwdVO {
    private String credential;
    private long expiresAt;
}
