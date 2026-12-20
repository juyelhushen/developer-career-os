package com.developercareeros.api.identity.controller;

import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import com.developercareeros.api.common.response.ApiErrorResponse;
import com.developercareeros.api.common.response.ApiResponse;
import com.developercareeros.api.identity.IdentityEmailNormalizer;
import com.developercareeros.api.identity.config.IdentityProperties;
import com.developercareeros.api.identity.dto.request.EmailRequest;
import com.developercareeros.api.identity.dto.request.LoginRequest;
import com.developercareeros.api.identity.dto.request.RegisterRequest;
import com.developercareeros.api.identity.dto.request.ResetPasswordRequest;
import com.developercareeros.api.identity.dto.request.VerifyEmailRequest;
import com.developercareeros.api.identity.dto.response.LoginResponse;
import com.developercareeros.api.identity.dto.response.RegisterResponse;
import com.developercareeros.api.identity.exception.IdentityException;
import com.developercareeros.api.identity.service.IdentityAuthService;
import com.developercareeros.api.identity.service.IssuedSession;
import com.developercareeros.api.identity.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Identity registration, authentication and session management")
public class AuthController {

    private static final String REGISTER_MESSAGE =
            "If the address is eligible, the registration request has been accepted.";
    private static final String VERIFY_MESSAGE = "Email verification completed.";
    private static final String RESEND_MESSAGE =
            "If the account requires verification, instructions will be sent.";
    private static final String FORGOT_MESSAGE =
            "If an active account exists, password reset instructions will be sent.";

    private final RegistrationService registrationService;
    private final IdentityAuthService authService;
    private final CurrentUserProvider currentUserProvider;
    private final IdentityProperties properties;

    public AuthController(
            RegistrationService registrationService,
            IdentityAuthService authService,
            CurrentUserProvider currentUserProvider,
            IdentityProperties properties
    ) {
        this.registrationService = registrationService;
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
        this.properties = properties;
    }

    @PostMapping("/register")
    @Operation(summary = "Register an account", description = "Returns a non-enumerating response and sends verification instructions when applicable.")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        RegisterResponse response = registrationService.register(request);
        return ResponseEntity.accepted().body(ApiResponse.success(REGISTER_MESSAGE, response));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify an email address")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request
    ) {
        authService.verifyEmail(request.token());
        return ResponseEntity.ok(ApiResponse.success(VERIFY_MESSAGE));
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Resend verification instructions")
    public ResponseEntity<ApiResponse<Void>> resendVerification(
            @Valid @RequestBody EmailRequest request,
            HttpServletRequest servletRequest
    ) {
        authService.resendVerification(request.email(), throttleKey(servletRequest, request.email()));
        return ResponseEntity.accepted().body(ApiResponse.success(RESEND_MESSAGE));
    }

    @PostMapping("/login")
//    @Operation(summary = "Authenticate with email and password")
    @Operation(
            summary = "Login",
            parameters = {
                    @Parameter(
                            name = "X-XSRF-TOKEN",
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "Copy the plain value from the XSRF-TOKEN cookie."
                    )
            }
    )
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {
        IssuedSession session = authService.login(request.email(), request.password());
        return sessionResponse(session, HttpStatus.OK);
    }

    @PostMapping("/refresh")
//    @Operation(summary = "Rotate the current refresh token")
    @Operation(
            summary = "Refresh",
            parameters = {
                    @Parameter(
                            name = "X-XSRF-TOKEN",
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "Copy the plain value from the XSRF-TOKEN cookie."
                    )
            }
    )
    public ResponseEntity<?> refresh(HttpServletRequest request) {
        String rawRefreshToken = readRefreshToken(request);
        try {
            return sessionResponse(authService.refresh(rawRefreshToken), HttpStatus.OK);
        } catch (IdentityException exception) {
            return ResponseEntity.status(exception.getStatus())
                    .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                    .body(ApiErrorResponse.of(exception.getCode(), exception.getMessage(), java.util.List.of()));
        }
    }

    @PostMapping("/logout")
//    @Operation(summary = "Revoke the current refresh-token session")
    @Operation(
            summary = "Logout",
            parameters = {
                    @Parameter(
                            name = "X-XSRF-TOKEN",
                            in = ParameterIn.HEADER,
                            required = true,
                            description = "Copy the plain value from the XSRF-TOKEN cookie."
                    )
            }
    )
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        authService.logout(readRefreshToken(request));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke all sessions for the authenticated user")
    public ResponseEntity<Void> logoutAll() {
        authService.logoutAll(currentUserProvider.getCurrentUserId());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    @DeleteMapping("/sessions/{familyId}")
    @Operation(summary = "Revoke one of the authenticated user's sessions")
    public ResponseEntity<Void> revokeSession(@PathVariable UUID familyId) {
        authService.revokeSession(currentUserProvider.getCurrentUserId(), familyId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request password-reset instructions")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody EmailRequest request,
            HttpServletRequest servletRequest
    ) {
        authService.forgotPassword(request.email(), throttleKey(servletRequest, request.email()));
        return ResponseEntity.accepted().body(ApiResponse.success(FORGOT_MESSAGE));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Set a new password using a reset token")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        authService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(ApiResponse.success("Password has been reset."));
    }

    @GetMapping("/csrf")
    @Operation(
            summary = "Issue a CSRF token for cookie-sensitive authentication requests",
            description = "Send the XSRF-TOKEN cookie value in the X-XSRF-TOKEN header for login, refresh, and logout. "
                    + "The response body contains a masked token for form parameters."
    )
    public ApiResponse<String> csrf(@Parameter(hidden = true) CsrfToken csrfToken) {
        return ApiResponse.success("CSRF token issued.", csrfToken.getToken());
    }

    private ResponseEntity<ApiResponse<LoginResponse>> sessionResponse(
            IssuedSession session,
            HttpStatus status
    ) {
        Duration maxAge = Duration.between(Instant.now(), session.refreshTokenExpiresAt());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshCookie(session.rawRefreshToken(), maxAge).toString())
                .body(ApiResponse.success("Authentication successful.", session.response()));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.refreshCookie().name(), value)
                .httpOnly(true)
                .secure(properties.refreshCookie().secure())
                .sameSite(properties.refreshCookie().sameSite())
                .path(properties.refreshCookie().path())
                .maxAge(maxAge)
                .build();
    }

    private String readRefreshToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> properties.refreshCookie().name().equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private String throttleKey(HttpServletRequest request, String email) {
        return request.getRemoteAddr() + ":" + IdentityEmailNormalizer.normalize(email);
    }
}
