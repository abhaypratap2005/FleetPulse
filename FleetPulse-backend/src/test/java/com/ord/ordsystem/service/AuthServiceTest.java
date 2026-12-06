package com.ord.ordsystem.service;

import com.ord.ordsystem.api.AuthApiModels.*;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.RefreshTokenRepository;
import com.ord.ordsystem.repository.UserRepository;
import com.ord.ordsystem.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService — unit tests")
class AuthServiceTest {

    @Mock UserRepository          userRepo;
    @Mock RefreshTokenRepository  tokenRepo;
    @Mock PasswordEncoder         passwordEncoder;
    @Mock JwtTokenProvider        jwtProvider;
    @Mock AuthenticationManager   authManager;

    @InjectMocks AuthService authService;

    private AppUser testUser;

    @BeforeEach
    void setup() {
        testUser = new AppUser(
                "alice@example.com",
                "$2a$10$hashed",
                "Alice",
                Set.of(UserRole.DISPATCHER)
        );
    }

    // ── register ──────────────────────────────────────────────

    @Test
    @DisplayName("register — succeeds for new email and assigns DISPATCHER role")
    void register_newEmail_succeeds() {
        when(userRepo.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hashed");
        when(userRepo.save(any())).thenReturn(testUser);

        var req = new RegisterRequest("alice@example.com", "password123", "Alice");
        UserResponse response = authService.register(req);

        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.roles()).contains(UserRole.DISPATCHER);
        verify(userRepo).save(any(AppUser.class));
    }

    @Test
    @DisplayName("register — throws 409 DomainException for duplicate email")
    void register_duplicateEmail_throws409() {
        when(userRepo.existsByEmail(anyString())).thenReturn(true);

        var req = new RegisterRequest("alice@example.com", "password123", "Alice");

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).getStatus()).isEqualTo(409))
                .hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("register — email is lowercased before saving")
    void register_emailIsLowercased() {
        when(userRepo.existsByEmail("upper@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        authService.register(new RegisterRequest("UPPER@EXAMPLE.COM", "pass1234", "Upper"));

        verify(userRepo).existsByEmail("upper@example.com");
    }

    // ── login ─────────────────────────────────────────────────

    @Test
    @DisplayName("login — returns token pair on valid credentials")
    void login_validCredentials_returnsTokenPair() {
        UUID userId = testUser.getId();
        var auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
        when(authManager.authenticate(any())).thenReturn(auth);
        when(userRepo.findById(userId)).thenReturn(Optional.of(testUser));
        when(jwtProvider.createAccessToken(any())).thenReturn("access.token.jwt");
        when(jwtProvider.getAccessTokenExpirySeconds()).thenReturn(900L);
        when(jwtProvider.getRefreshTokenExpirySeconds()).thenReturn(604800L);
        when(tokenRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TokenResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(response.accessToken()).isEqualTo("access.token.jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.refreshToken()).isNotBlank();
        verify(tokenRepo).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("login — throws 401 on bad credentials")
    void login_badCredentials_throws401() {
        when(authManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "wrong")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).getStatus()).isEqualTo(401));
    }

    // ── refresh ───────────────────────────────────────────────

    @Test
    @DisplayName("refresh — rotates token and returns new pair")
    void refresh_validToken_rotatesAndReturnsNewPair() {
        String rawToken = "some-valid-raw-token";
        String hash = AuthService.sha256(rawToken);
        RefreshToken stored = new RefreshToken(testUser, hash, OffsetDateTime.now().plusDays(7));

        when(tokenRepo.findByTokenHash(hash)).thenReturn(Optional.of(stored));
        when(jwtProvider.createAccessToken(any())).thenReturn("new.access.jwt");
        when(jwtProvider.getAccessTokenExpirySeconds()).thenReturn(900L);
        when(jwtProvider.getRefreshTokenExpirySeconds()).thenReturn(604800L);
        when(tokenRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TokenResponse response = authService.refresh(new RefreshRequest(rawToken));

        assertThat(response.accessToken()).isEqualTo("new.access.jwt");
        assertThat(stored.isRevoked()).isTrue(); // old token revoked
    }

    @Test
    @DisplayName("refresh — throws 401 for unknown token")
    void refresh_unknownToken_throws401() {
        when(tokenRepo.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("ghost-token")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).getStatus()).isEqualTo(401));
    }

    @Test
    @DisplayName("refresh — throws 401 for expired token")
    void refresh_expiredToken_throws401() {
        String raw = "expired-token";
        String hash = AuthService.sha256(raw);
        RefreshToken expired = new RefreshToken(testUser, hash, OffsetDateTime.now().minusDays(1));
        when(tokenRepo.findByTokenHash(hash)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(raw)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).getStatus()).isEqualTo(401));
    }

    // ── sha256 helper ─────────────────────────────────────────

    @Test
    @DisplayName("sha256 — same input always produces same hash")
    void sha256_deterministic() {
        String h1 = AuthService.sha256("my-token");
        String h2 = AuthService.sha256("my-token");
        assertThat(h1).isEqualTo(h2).isNotBlank();
    }

    @Test
    @DisplayName("sha256 — different inputs produce different hashes")
    void sha256_differentInputs() {
        assertThat(AuthService.sha256("token-a")).isNotEqualTo(AuthService.sha256("token-b"));
    }
}
