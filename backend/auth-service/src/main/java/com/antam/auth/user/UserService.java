package com.antam.auth.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private final AuthUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Duration emailVerificationExpiration;
    private final Duration passwordResetExpiration;

    public UserService(AuthUserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.auth.email-verification-expiration}") Duration emailVerificationExpiration,
            @Value("${app.auth.password-reset-expiration}") Duration passwordResetExpiration) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationExpiration = emailVerificationExpiration;
        this.passwordResetExpiration = passwordResetExpiration;
    }

    @Transactional
    public IssuedActionToken register(String email, String password, String fullName) {
        var normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.findByEmailIgnoreCase(normalized).isPresent()) {
            throw new IllegalArgumentException("Email đã được sử dụng.");
        }
        var user = new AuthUser(UUID.randomUUID().toString(), normalized,
                passwordEncoder.encode(password), fullName.trim(), "LOCAL", null, null);
        var token = newToken();
        user.prepareEmailVerification(hash(token), Instant.now().plus(emailVerificationExpiration));
        return new IssuedActionToken(users.save(user), token);
    }

    @Transactional(readOnly = true)
    public AuthUser authenticate(String email, String password) {
        var user = users.findByEmailIgnoreCase(email.trim())
                .filter(AuthUser::isActive)
                .orElseThrow(() -> new BadCredentialsException("Email hoặc mật khẩu không đúng."));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BadCredentialsException("Email hoặc mật khẩu không đúng.");
        }
        if (!user.isEmailVerified()) {
            throw new IllegalArgumentException(
                    "Email chưa được xác minh. Vui lòng kiểm tra hộp thư hoặc gửi lại email xác minh.");
        }
        return user;
    }

    @Transactional
    public Optional<IssuedActionToken> requestEmailVerification(String email) {
        var user = users.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty() || user.get().isEmailVerified() || !user.get().isActive()) {
            return Optional.empty();
        }
        var token = newToken();
        user.get().prepareEmailVerification(hash(token), Instant.now().plus(emailVerificationExpiration));
        return Optional.of(new IssuedActionToken(users.save(user.get()), token));
    }

    @Transactional
    public AuthUser verifyEmail(String token) {
        var user = users.findByEmailVerificationTokenHash(hash(token))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Link xác minh không hợp lệ hoặc đã được sử dụng."));
        if (expired(user.getEmailVerificationExpiresAt())) {
            throw new IllegalArgumentException(
                    "Link xác minh đã hết hạn. Vui lòng yêu cầu gửi lại email xác minh.");
        }
        user.verifyEmail();
        return users.save(user);
    }

    @Transactional
    public Optional<IssuedActionToken> requestPasswordReset(String email) {
        var user = users.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty() || !user.get().isActive() || !user.get().isEmailVerified()
                || user.get().getPasswordHash() == null) {
            return Optional.empty();
        }
        var token = newToken();
        user.get().preparePasswordReset(hash(token), Instant.now().plus(passwordResetExpiration));
        return Optional.of(new IssuedActionToken(users.save(user.get()), token));
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        var user = users.findByPasswordResetTokenHash(hash(token))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Link đặt lại mật khẩu không hợp lệ hoặc đã được sử dụng."));
        if (expired(user.getPasswordResetExpiresAt())) {
            throw new IllegalArgumentException(
                    "Link đặt lại mật khẩu đã hết hạn. Vui lòng gửi yêu cầu mới.");
        }
        user.resetPassword(passwordEncoder.encode(newPassword));
        users.save(user);
    }

    @Transactional
    public AuthUser upsertSocial(String provider, String providerId, String email,
                                 String fullName, String avatarUrl) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Nhà cung cấp chưa trả về email.");
        }
        var normalized = email.trim().toLowerCase(Locale.ROOT);
        var user = users.findByEmailIgnoreCase(normalized)
                .orElseGet(() -> new AuthUser(UUID.randomUUID().toString(), normalized, null,
                        fullName, provider, providerId, avatarUrl));
        user.linkSocial(provider, providerId, fullName, avatarUrl);
        return users.save(user);
    }

    private boolean expired(Instant expiresAt) {
        return expiresAt == null || !expiresAt.isAfter(Instant.now());
    }

    private String newToken() {
        var bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token không được để trống.");
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 không khả dụng.", exception);
        }
    }

    public record IssuedActionToken(AuthUser user, String token) {}
}
