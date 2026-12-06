package com.ord.ordsystem.api;

import com.ord.ordsystem.domain.AppUser;
import com.ord.ordsystem.domain.UserRole;
import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * Request/response records for authentication and user management endpoints.
 */
public final class AuthApiModels {

    private AuthApiModels() {}

    // ── Requests ──────────────────────────────────────────────

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @Size(max = 100) String fullName) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {}

    public record RefreshRequest(
            @NotBlank String refreshToken) {}

    public record UpdateRolesRequest(
            @NotNull @Size(min = 1) Set<UserRole> roles) {}

    // ── Responses ─────────────────────────────────────────────

    /**
     * Token pair returned on login/refresh.
     * Access token: short-lived (default 15 min).
     * Refresh token: longer-lived (default 7 days) — store securely.
     */
    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            String refreshToken) {
        public static TokenResponse of(String access, long expiresIn, String refresh) {
            return new TokenResponse(access, "Bearer", expiresIn, refresh);
        }
    }

    public record UserResponse(
            UUID id,
            String email,
            String fullName,
            Set<UserRole> roles,
            boolean enabled,
            OffsetDateTime createdAt) {
        public static UserResponse from(AppUser u) {
            return new UserResponse(
                    u.getId(), u.getEmail(), u.getFullName(),
                    u.getRoles(), u.isEnabled(), u.getCreatedAt());
        }
    }
}
