package com.developercareeros.api.identity.service;

import java.util.UUID;

public interface IdentityAuthService {

    void verifyEmail(String rawToken);

    void resendVerification(String email, String throttleKey);

    IssuedSession login(String email, String password);

    IssuedSession refresh(String rawRefreshToken);

    void logout(String rawRefreshToken);

    void logoutAll(UUID userId);

    void revokeSession(UUID userId, UUID familyId);

    void forgotPassword(String email, String throttleKey);

    void resetPassword(String rawToken, String newPassword);
}
