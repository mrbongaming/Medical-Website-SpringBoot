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
    private static final Duration EMAIL_VERIFICATION_CODE_EXPIRATION = Duration.ofMinutes(2);
    private final AuthUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Duration passwordResetExpiration;

    public UserService(AuthUserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.auth.password-reset-expiration}") Duration passwordResetExpiration) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.passwordResetExpiration = passwordResetExpiration;
    }

    @Transactional
    public RegistrationVerification register(String email, String password, String fullName) {
        var normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.findByEmailIgnoreCase(normalized).isPresent()) {
            throw new IllegalArgumentException("Email đã được sử dụng.");
        }
        var user = new AuthUser(UUID.randomUUID().toString(), normalized,
                passwordEncoder.encode(password), fullName.trim(), "LOCAL", null, null);
        var code = newVerificationCode();
        user.prepareEmailVerification(passwordEncoder.encode(code),
                Instant.now().plus(EMAIL_VERIFICATION_CODE_EXPIRATION));
        return new RegistrationVerification(users.save(user), code);
    }

    @Transactional(readOnly = true)
    public AuthUser authenticate(String email, String password) {
        var user = users.findByEmailIgnoreCase(email.trim())
                .filter(AuthUser::isActive)
                .orElseThrow(() -> new BadCredentialsException("Email hoặc mật khẩu không đúng."));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BadCredentialsException("Email hoặc mật khẩu không đúng.");
        }
        return user;
    }

    @Transactional
    public IssuedVerificationCode resendEmailVerification(String userId) {
        var user = requireUser(userId);
        if (user.isEmailVerified()) {
            throw new IllegalArgumentException("Email đã được xác minh.");
        }
        var code = newVerificationCode();
        while (user.getEmailVerificationCodeHash() != null
                && passwordEncoder.matches(code, user.getEmailVerificationCodeHash())) {
            code = newVerificationCode();
        }
        var expiresAt = Instant.now().plus(EMAIL_VERIFICATION_CODE_EXPIRATION);
        user.prepareEmailVerification(passwordEncoder.encode(code), expiresAt);
        return new IssuedVerificationCode(users.save(user), code, expiresAt);
    }

    @Transactional
    public AuthUser verifyEmail(String userId, String code) {
        var user = requireUser(userId);
        if (user.isEmailVerified()) {
            throw new IllegalArgumentException("Email đã được xác minh.");
        }
        if (expired(user.getEmailVerificationExpiresAt())) {
            throw new IllegalArgumentException(
                    "Mã xác minh đã hết hạn. Vui lòng yêu cầu gửi mã mới.");
        }
        if (user.getEmailVerificationCodeHash() == null
                || !passwordEncoder.matches(code, user.getEmailVerificationCodeHash())) {
            throw new IllegalArgumentException("Mã xác minh không đúng.");
        }
        user.verifyEmail();
        return users.save(user);
    }

    @Transactional(readOnly = true)
    public AuthUser getById(String userId) {
        return requireUser(userId);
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

    private String newVerificationCode() {
        return String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private AuthUser requireUser(String userId) {
        return users.findById(userId)
                .filter(AuthUser::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không hợp lệ hoặc đã bị khóa."));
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
    public record IssuedVerificationCode(AuthUser user, String code, Instant expiresAt) {}
    public record RegistrationVerification(AuthUser user, String code) {}
}
