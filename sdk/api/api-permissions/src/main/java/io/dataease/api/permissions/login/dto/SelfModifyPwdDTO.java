package io.dataease.api.permissions.login.dto;

import lombok.Data;

/** Only a browser-bound, one-time password-change credential is accepted. */
@Data
public class SelfModifyPwdDTO {
    private String credential;
    private String newPwd;
    private String confirmPwd;
}
