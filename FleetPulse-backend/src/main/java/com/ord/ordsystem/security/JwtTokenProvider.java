package com.ord.ordsystem.security;

import com.ord.ordsystem.domain.AppUser;
import com.ord.ordsystem.domain.UserRole;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Creates and validates JWT access tokens using HMAC-SHA-256.
 * <p>
 * Access token claims:
 * <ul>
 *   <li>{@code sub}   — user UUID</li>
 *   <li>{@code email} — user email (read-only display)</li>
 *   <li>{@code roles} — list of role strings</li>
 *   <li>{@code iss}, {@code iat}, {@code exp}</li>
 * </ul>
 */
@Component
public class JwtTokenProvider {

    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_EMAIL = "email";

    private final JwtProperties props;
    private final SecretKey signingKey;

    public JwtTokenProvider(JwtProperties props) {
        this.props = props;
        // Key must be at least 256 bits for HS256
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(props.getSecret()));
    }

    // ── Token creation ────────────────────────────────────────

    public String createAccessToken(AppUser user) {
        long nowMs  = System.currentTimeMillis();
        long expMs  = nowMs + props.getAccessTokenExpirySeconds() * 1_000L;

        List<String> roles = user.getRoles().stream()
                .map(UserRole::name)
                .sorted()
                .collect(Collectors.toList());

        return Jwts.builder()
                .subject(user.getId().toString())
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_ROLES, roles)
                .issuer(props.getIssuer())
                .issuedAt(new Date(nowMs))
                .expiration(new Date(expMs))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    // ── Token validation & parsing ────────────────────────────

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(props.getIssuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Extract userId from a validated claims object. */
    public UUID extractUserId(Claims claims) {
        return UUID.fromString(claims.getSubject());
    }

    /** Extract role list from a validated claims object. */
    @SuppressWarnings("unchecked")
    public List<String> extractRoles(Claims claims) {
        return (List<String>) claims.get(CLAIM_ROLES, List.class);
    }

    public long getAccessTokenExpirySeconds() {
        return props.getAccessTokenExpirySeconds();
    }

    public long getRefreshTokenExpirySeconds() {
        return props.getRefreshTokenExpirySeconds();
    }
}
