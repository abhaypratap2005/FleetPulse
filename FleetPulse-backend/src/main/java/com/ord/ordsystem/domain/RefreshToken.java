package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    /** SHA-256 hash of the raw token — never store plaintext */
    @Column(name = "token_hash", nullable = false, unique = true, length = 255)
    private String tokenHash;

    @Column(name = "issued_at", nullable = false)
    private OffsetDateTime issuedAt;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(nullable = false)
    private boolean revoked = false;

    protected RefreshToken() {}

    public RefreshToken(AppUser user, String tokenHash, OffsetDateTime expiresAt) {
        this.id        = UUID.randomUUID();
        this.user      = user;
        this.tokenHash = tokenHash;
        this.issuedAt  = OffsetDateTime.now();
        this.expiresAt = expiresAt;
    }

    public UUID getId()               { return id; }
    public AppUser getUser()          { return user; }
    public String getTokenHash()      { return tokenHash; }
    public OffsetDateTime getIssuedAt()  { return issuedAt; }
    public OffsetDateTime getExpiresAt() { return expiresAt; }
    public boolean isRevoked()        { return revoked; }

    public boolean isExpired()        { return OffsetDateTime.now().isAfter(expiresAt); }
    public boolean isValid()          { return !revoked && !isExpired(); }

    public void revoke()              { this.revoked = true; }
}
