package io.dataease.api.permissions.login.api;

import io.dataease.api.permissions.login.dto.MfaLoginDTO;
import io.dataease.api.permissions.login.dto.SelfModifyPwdDTO;
import io.dataease.api.permissions.login.vo.SelfModifyPwdVO;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public interface SelfModifyPwdApi {
    @Operation(summary = "验证到期自助改密 MFA")
    @PostMapping("/login/selfModifyPwd/verify")
    SelfModifyPwdVO verify(@RequestBody MfaLoginDTO request);

    @Operation(summary = "保存到期自助修改的密码")
    @PostMapping("/login/selfModifyPwd/save")
    void save(@RequestBody SelfModifyPwdDTO request);

    @Operation(summary = "取消到期自助改密")
    @PostMapping("/login/selfModifyPwd/cancel")
    void cancel(@RequestBody SelfModifyPwdDTO request);
}
