package io.dataease.api.permissions.user.api;

/** Internal extension contract. Verification and write authorization are never HTTP endpoints. */
public interface PlatformBindingVerifier {
    interface Providers {
        java.util.Set<Integer> enabledOrigins();
    }

    default PlatformBindApi.VerificationMethod verificationMethod() {
        return PlatformBindApi.VerificationMethod.UNAVAILABLE;
    }

    PlatformBindApi.Prepared issue(PlatformBindApi.Request request, String configuredRedirectUri);

    void verifyAndConsume(String state, int origin, String configuredRedirectUri);

    PlatformBindApi.Identity stage(int origin, String account);
    PlatformBindApi.Identity preview(String state);
    void confirm(String state);
    void cancel(String state);
    String ldapIdentity(String name, String pwd);
}
