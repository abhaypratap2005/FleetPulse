package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.*;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "full_name", length = 100)
    private String fullName;

    @Column(nullable = false)
    private boolean enabled = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Set<UserRole> roles = new HashSet<>();

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    protected AppUser() {}

    public AppUser(String email, String passwordHash, String fullName, Set<UserRole> roles) {
        this.id           = UUID.randomUUID();
        this.email        = email;
        this.passwordHash = passwordHash;
        this.fullName     = fullName;
        this.roles        = new HashSet<>(roles);
        this.createdAt    = OffsetDateTime.now();
        this.updatedAt    = createdAt;
    }

    @PreUpdate
    void touch() { this.updatedAt = OffsetDateTime.now(); }

    // ── Getters ───────────────────────────────────────────────
    public UUID getId()           { return id; }
    public String getEmail()      { return email; }
    public String getPasswordHash(){ return passwordHash; }
    public String getFullName()   { return fullName; }
    public boolean isEnabled()    { return enabled; }
    public Set<UserRole> getRoles(){ return Collections.unmodifiableSet(roles); }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }

    // ── Mutations ─────────────────────────────────────────────
    public void setRoles(Set<UserRole> roles) {
        this.roles.clear();
        this.roles.addAll(roles);
    }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
