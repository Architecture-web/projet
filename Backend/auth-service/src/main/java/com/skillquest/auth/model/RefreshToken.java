package com.skillquest.auth.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 128)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Instant expiryDate;

    @Column(nullable = false)
    private Boolean isRevoked = false;

    /** Jeton d'accès délivré avec ce refresh token : permet de le révoquer quand le compte est bloqué. */
    @Column(length = 64)
    private String accessJti;

    private Instant accessExpiresAt;

    public RefreshToken() {}

    public RefreshToken(String token, User user, Instant expiryDate) {
        this.token = token;
        this.user = user;
        this.expiryDate = expiryDate;
        this.isRevoked = false;
    }

    public void setAccessToken(String jti, Instant expiresAt) {
        this.accessJti = jti;
        this.accessExpiresAt = expiresAt;
    }

    public String getAccessJti() {
        return accessJti;
    }

    public Instant getAccessExpiresAt() {
        return accessExpiresAt;
    }

    public Long getId() {
        return id;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Instant getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(Instant expiryDate) {
        this.expiryDate = expiryDate;
    }

    public Boolean getIsRevoked() {
        return isRevoked;
    }

    public void setIsRevoked(Boolean revoked) {
        isRevoked = revoked;
    }

    public boolean isExpired() {
        return Instant.now().isAfter(this.expiryDate);
    }
}
