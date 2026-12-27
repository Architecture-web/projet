package com.skillquest.auth.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = true, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 80)
    private String firstName;

    @Column(nullable = false, length = 80)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthProvider provider = AuthProvider.LOCAL;

    @Column(length = 120)
    private String providerId;

    @Column(length = 255)
    private String avatarUrl;

    @Column(nullable = false)
    private Boolean isActive = true;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private Boolean emailVerified = true;

    @Column(length = 128)
    private String verificationCodeHash;

    private Instant verificationCodeExpiry;

    /** Profil joueur créé dans gamification-service (vrai par défaut pour les comptes antérieurs à cette colonne). */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private Boolean profileSynced = false;

    /** UserRegisteredEvent confirmé par RabbitMQ. */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private Boolean registrationPublished = false;

    @Column(nullable = false)
    private Integer reportCount = 0;

    /** Date et motif du blocage, par un administrateur ou après des signalements ; null si le compte n'est pas bloqué. */
    private Instant blockedAt;

    @Column(length = 255)
    private String blockedReason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();

    public User() {
        this.id = UUID.randomUUID();
    }

    public User(String email, String passwordHash, String firstName, String lastName) {
        this.id = UUID.randomUUID();
        this.email = email;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.provider = AuthProvider.LOCAL;
        this.isActive = true;
        this.reportCount = 0;
        this.createdAt = Instant.now();
    }

    public User(String email, String firstName, String lastName, AuthProvider provider, String providerId, String avatarUrl) {
        this.id = UUID.randomUUID();
        this.email = email;
        this.passwordHash = null; // OAuth User
        this.firstName = firstName;
        this.lastName = lastName;
        this.provider = provider;
        this.providerId = providerId;
        this.avatarUrl = avatarUrl;
        this.isActive = true;
        this.reportCount = 0;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public AuthProvider getProvider() {
        return provider;
    }

    public void setProvider(AuthProvider provider) {
        this.provider = provider;
    }

    public String getProviderId() {
        return providerId;
    }

    public void setProviderId(String providerId) {
        this.providerId = providerId;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean active) {
        isActive = active;
    }

    public Boolean getEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(Boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public String getVerificationCodeHash() {
        return verificationCodeHash;
    }

    public void setVerificationCodeHash(String verificationCodeHash) {
        this.verificationCodeHash = verificationCodeHash;
    }

    public Instant getVerificationCodeExpiry() {
        return verificationCodeExpiry;
    }

    public void setVerificationCodeExpiry(Instant verificationCodeExpiry) {
        this.verificationCodeExpiry = verificationCodeExpiry;
    }

    public Boolean getProfileSynced() {
        return profileSynced;
    }

    public Boolean getRegistrationPublished() {
        return registrationPublished;
    }

    public Integer getReportCount() {
        return reportCount;
    }

    public void setReportCount(Integer reportCount) {
        this.reportCount = reportCount;
    }

    public void incrementReportCount() {
        this.reportCount = (this.reportCount == null ? 0 : this.reportCount) + 1;
        if (this.reportCount >= 3 && !isBlocked()) {
            block("Signalements d'abus répétés");
        }
    }

    /** Bloque le compte, quel que soit son mode d'inscription. */
    public void block(String reason) {
        this.isActive = false;
        this.blockedAt = Instant.now();
        this.blockedReason = reason;
    }

    /** Débloque le compte et remet les signalements à zéro. Un e-mail jamais vérifié reste à vérifier. */
    public void unblock() {
        this.isActive = Boolean.TRUE.equals(emailVerified);
        this.blockedAt = null;
        this.blockedReason = null;
        this.reportCount = 0;
    }

    /** Les comptes suspendus avant l'ajout de blockedAt sont inactifs alors que leur e-mail est vérifié. */
    public boolean isBlocked() {
        return blockedAt != null || (!Boolean.TRUE.equals(isActive) && Boolean.TRUE.equals(emailVerified));
    }

    public Instant getBlockedAt() {
        return blockedAt;
    }

    public String getBlockedReason() {
        return blockedReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public void setRoles(Set<Role> roles) {
        this.roles = roles;
    }

    public void addRole(Role role) {
        this.roles.add(role);
    }
}
