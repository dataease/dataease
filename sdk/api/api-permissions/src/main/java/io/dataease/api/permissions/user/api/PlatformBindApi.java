package io.dataease.api.permissions.user.api;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;

@io.dataease.license.config.XpackResource
public interface PlatformBindApi {
    @GetMapping("/verificationMethod")
    default VerificationMethod verificationMethod() {
        return VerificationMethod.UNAVAILABLE;
    }

    enum VerificationMethod { MFA, PASSWORD, UNAVAILABLE }

    @PostMapping("/prepare")
    Prepared prepare(@RequestBody Request request);

    record Request(Integer origin, String returnPath, String pwd, String mfaCode) { }

    @PostMapping("/exchange")
    Identity exchange(@RequestBody Exchange request);

    @PostMapping("/preview")
    Identity preview(@RequestBody State request);

    @PostMapping("/confirm")
    void confirm(@RequestBody State request);

    @PostMapping("/cancel")
    void cancel(@RequestBody State request);

    record State(String state) { }
    record Exchange(String state, int origin, String code, String name, String pwd) { }
    record Identity(int origin, String account, boolean conflict) { }
    record Account(int origin, String account) { }
    record OAuth2(String authEndpoint, String clientId, String scope, String codeChallenge, String codeChallengeMethod) { }
    record Prepared(String state, int origin, String redirectUri, String returnPath, long expiresAt,
                    OAuth2 oauth2, String codeKey) {
        public Prepared(String state, int origin, String redirectUri, String returnPath, long expiresAt) {
            this(state, origin, redirectUri, returnPath, expiresAt, null, null);
        }
    }
}
