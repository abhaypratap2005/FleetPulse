package com.ord.ordsystem.service;

import com.ord.ordsystem.api.AuthApiModels.*;
import com.ord.ordsystem.domain.AppUser;
import com.ord.ordsystem.domain.RefreshToken;
import com.ord.ordsystem.domain.UserRole;
import com.ord.ordsystem.repository.RefreshTokenRepository;
import com.ord.ordsystem.repository.UserRepository;
import com.ord.ordsystem.security.JwtTokenProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;

/**
 * Handles all authentication operations:
 * registration, login, token refresh and logout.
 * <p>
 * Refresh tokens are:
 * <ul>
 *   <li>Generated as cryptographically random 256-bit values.</li>
 *   <li>Stored only as a SHA-256 hash — never the raw value.</li>
 *   <li>Single-use with rotation on each refresh.</li>
 * </ul>
 */
@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository         userRepo;
    private final RefreshTokenRepository tokenRepo;
    private final PasswordEncoder        passwordEncoder;
    private final JwtTokenProvider       jwtProvider;
    private final AuthenticationManager  authManager;

    public AuthService(UserRepository userRepo,
                       RefreshTokenRepository tokenRepo,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtProvider,
                       AuthenticationManager authManager) {
        this.userRepo        = userRepo;
        this.tokenRepo       = tokenRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider     = jwtProvider;
        this.authManager     = authManager;
    }

    // ── Register ──────────────────────────────────────────────

    @Transactional
    public UserResponse register(RegisterRequest req) {
        String email = req.email().toLowerCase();
        if (userRepo.existsByEmail(email))
            throw new DomainException("EMAIL_TAKEN", "An account with this email already exists", 409);

        AppUser user = new AppUser(
                email,
                passwordEncoder.encode(req.password()),
                req.fullName(),
                Set.of(UserRole.DISPATCHER)   // default role for self-registration
        );
        return UserResponse.from(userRepo.save(user));
    }

    // ── Login ─────────────────────────────────────────────────

    @Transactional
    public TokenResponse login(LoginRequest req) {
        // Delegate to Spring Security's authentication manager — handles bad creds uniformly
        try {
            var authentication = authManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            req.email().toLowerCase(), req.password()));
            // sub is userId UUID (set in UserDetailsServiceImpl)
            UUID userId = UUID.fromString(authentication.getName());
            AppUser user = userRepo.findById(userId)
                    .orElseThrow(() -> new DomainException("USER_NOT_FOUND", "User not found", 404));
            return issueTokenPair(user);
        } catch (org.springframework.security.core.AuthenticationException e) {
            // Surface as 401 — do not differentiate "wrong email" vs "wrong password"
            throw new DomainException("INVALID_CREDENTIALS", "Email or password is incorrect", 401);
        }
    }

    // ── Refresh ───────────────────────────────────────────────

    @Transactional
    public TokenResponse refresh(RefreshRequest req) {
        String hash = sha256(req.refreshToken());
        RefreshToken stored = tokenRepo.findByTokenHash(hash)
                .orElseThrow(() -> new DomainException("INVALID_REFRESH_TOKEN", "Refresh token not found", 401));

        if (!stored.isValid())
            throw new DomainException("INVALID_REFRESH_TOKEN", "Refresh token is expired or revoked", 401);

        // Rotate: revoke old, issue new pair
        stored.revoke();
        AppUser user = stored.getUser();
        return issueTokenPair(user);
    }

    // ── Logout ────────────────────────────────────────────────

    @Transactional
    public void logout(UUID userId) {
        tokenRepo.revokeAllForUser(userId);
    }

    // ── User management ───────────────────────────────────────

    @Transactional(readOnly = true)
    public AppUser getUser(UUID id) {
        return userRepo.findById(id)
                .orElseThrow(() -> new DomainException("USER_NOT_FOUND", "User not found", 404));
    }

    @Transactional(readOnly = true)
    public java.util.List<AppUser> listUsers() {
        return userRepo.findAll();
    }

    @Transactional
    public AppUser updateRoles(UUID userId, Set<UserRole> roles) {
        AppUser user = getUser(userId);
        user.setRoles(roles);
        return userRepo.save(user);
    }

    // ── Helpers ───────────────────────────────────────────────

    private TokenResponse issueTokenPair(AppUser user) {
        String accessToken  = jwtProvider.createAccessToken(user);
        String rawRefresh   = generateRawRefreshToken();
        String hashedRefresh = sha256(rawRefresh);

        OffsetDateTime expiresAt = OffsetDateTime.now()
                .plusSeconds(jwtProvider.getRefreshTokenExpirySeconds());
        tokenRepo.save(new RefreshToken(user, hashedRefresh, expiresAt));

        return TokenResponse.of(accessToken, jwtProvider.getAccessTokenExpirySeconds(), rawRefresh);
    }

    private static String generateRawRefreshToken() {
        byte[] bytes = new byte[32]; // 256 bits
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
