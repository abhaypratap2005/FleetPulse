package com.ord.ordsystem.api;

import com.ord.ordsystem.api.AuthApiModels.*;
import com.ord.ordsystem.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * User management endpoints.
 * <ul>
 *   <li>{@code GET /users/me}        — any authenticated user</li>
 *   <li>{@code GET /users}           — ADMIN only</li>
 *   <li>{@code PATCH /users/{id}/roles} — ADMIN only</li>
 * </ul>
 */
@Tag(name = "Users", description = "User profile and role management")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    /** GET /api/v1/users/me — returns the current authenticated user's profile. */
    @Operation(summary = "Get current user profile and roles")
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public UserResponse me(Authentication authentication) {
        UUID userId = (UUID) authentication.getPrincipal();
        return UserResponse.from(authService.getUser(userId));
    }

    /** GET /api/v1/users — ADMIN: list all registered users. */
    @Operation(summary = "List all users (ADMIN only)")
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> list() {
        return authService.listUsers().stream().map(UserResponse::from).toList();
    }

    /**
     * PATCH /api/v1/users/{id}/roles — ADMIN: replace a user's role set.
     * Changes are audited implicitly via updated_at on AppUser.
     */
    @Operation(summary = "Replace user roles (ADMIN only)")
    @PatchMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse updateRoles(@PathVariable UUID id,
                                    @Valid @RequestBody UpdateRolesRequest request) {
        return UserResponse.from(authService.updateRoles(id, request.roles()));
    }
}
