package com.antam.auth.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "auth_users")
public class AuthUser {
    @Id private String id;
    @Column(nullable = false, unique = true) private String email;
    @Column(name = "password_hash") private String passwordHash;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "avatar_url") private String avatarUrl;
    @Column(nullable = false) private String provider;
    @Column(name = "provider_id") private String providerId;
    @Column(nullable = false) private String role;
    private boolean active;
    @Column(name = "email_verified", nullable = false) private boolean emailVerified;
    @Column(name = "email_verified_at") private Instant emailVerifiedAt;
    @Column(name = "email_verification_token_hash", length = 64)
    private String emailVerificationTokenHash;
    @Column(name = "email_verification_expires_at") private Instant emailVerificationExpiresAt;
    @Column(name = "registration_session_token_hash", length = 64)
    private String registrationSessionTokenHash;
    @Column(name = "registration_session_expires_at") private Instant registrationSessionExpiresAt;
    @Column(name = "password_reset_token_hash", length = 64) private String passwordResetTokenHash;
    @Column(name = "password_reset_expires_at") private Instant passwordResetExpiresAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected AuthUser() {}

    public AuthUser(String id, String email, String passwordHash, String fullName, String provider,
                    String providerId, String avatarUrl) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.provider = provider;
        this.providerId = providerId;
        this.avatarUrl = avatarUrl;
        this.role = "PATIENT";
        this.active = true;
        this.emailVerified = !"LOCAL".equalsIgnoreCase(provider);
        this.emailVerifiedAt = emailVerified ? Instant.now() : null;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void linkSocial(String provider, String providerId, String fullName, String avatarUrl) {
        this.provider = provider;
        this.providerId = providerId;
        this.fullName = fullName;
        this.avatarUrl = avatarUrl;
        this.emailVerified = true;
        this.emailVerifiedAt = emailVerifiedAt == null ? Instant.now() : emailVerifiedAt;
        this.emailVerificationTokenHash = null;
        this.emailVerificationExpiresAt = null;
        this.registrationSessionTokenHash = null;
        this.registrationSessionExpiresAt = null;
        this.updatedAt = Instant.now();
    }

    public void prepareEmailVerification(String tokenHash, Instant expiresAt) {
        this.emailVerificationTokenHash = tokenHash;
        this.emailVerificationExpiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }

    public void prepareRegistrationSession(String tokenHash, Instant expiresAt) {
        this.registrationSessionTokenHash = tokenHash;
        this.registrationSessionExpiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }

    public void verifyEmail() {
        this.emailVerified = true;
        this.emailVerifiedAt = Instant.now();
        this.emailVerificationTokenHash = null;
        this.emailVerificationExpiresAt = null;
        this.registrationSessionTokenHash = null;
        this.registrationSessionExpiresAt = null;
        this.updatedAt = Instant.now();
    }

    public void preparePasswordReset(String tokenHash, Instant expiresAt) {
        this.passwordResetTokenHash = tokenHash;
        this.passwordResetExpiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }

    public void resetPassword(String encodedPassword) {
        this.passwordHash = encodedPassword;
        this.passwordResetTokenHash = null;
        this.passwordResetExpiresAt = null;
        this.updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getFullName() { return fullName; }
    public String getAvatarUrl() { return avatarUrl; }
    public String getProvider() { return provider; }
    public String getRole() { return role; }
    public boolean isActive() { return active; }
    public boolean isEmailVerified() { return emailVerified; }
    public Instant getEmailVerificationExpiresAt() { return emailVerificationExpiresAt; }
    public Instant getRegistrationSessionExpiresAt() { return registrationSessionExpiresAt; }
    public Instant getPasswordResetExpiresAt() { return passwordResetExpiresAt; }
}
