package com.antam.auth.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.antam.auth.api.AuthController;
import com.antam.auth.api.RegisterRequest;
import com.antam.auth.notification.entity.NotificationOutboxEvent;
import com.antam.auth.notification.repository.NotificationOutboxRepository;

import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth-user-service;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@Transactional
class UserServiceTests {
    @Autowired private UserService users;
    @Autowired private AuthUserRepository repository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuthController authController;
    @Autowired private NotificationOutboxRepository notificationOutbox;

    @Test
    void registrationStoresVerificationEmailInOutbox() {
        var email = "outbox-" + java.util.UUID.randomUUID() + "@example.com";

        authController.register(new RegisterRequest(email, "StrongPassword123", "Outbox User"));

        var event = notificationOutbox.findByStatusForUpdate(
                        NotificationOutboxEvent.PENDING, PageRequest.of(0, 25)).stream()
                .filter(row -> "EMAIL_VERIFICATION".equals(row.getEventType()))
                .findFirst()
                .orElseThrow();
        assertThat(event.getStatus()).isEqualTo(NotificationOutboxEvent.PENDING);
        assertThat(event.getPayload())
                .containsEntry("to", email)
                .containsEntry("name", "Outbox User");
        assertThat(event.getPayload().get("code")).matches("\\d{6}");
    }

    @Test
    void verificationCodeIsSixDigitsStoredHashedAndSingleUse() {
        var issued = users.register("verify@example.com", "OldPassword123", "Người kiểm thử");

        assertThat(issued.code()).matches("\\d{6}");
        assertThat(issued.user().getEmailVerificationCodeHash()).isNotEqualTo(issued.code());
        assertThat(issued.user().getEmailVerificationExpiresAt()).isAfter(java.time.Instant.now());
        assertThat(issued.user().getEmailVerificationExpiresAt())
                .isBeforeOrEqualTo(java.time.Instant.now().plus(java.time.Duration.ofMinutes(2)));
        assertThat(users.authenticate("verify@example.com", "OldPassword123").isEmailVerified())
                .isFalse();

        var wrongCode = "000000".equals(issued.code()) ? "000001" : "000000";
        assertThatThrownBy(() -> users.verifyEmail(issued.user().getId(), wrongCode))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không đúng");
        users.verifyEmail(issued.user().getId(), issued.code());

        assertThat(users.authenticate("verify@example.com", "OldPassword123").isEmailVerified())
                .isTrue();
        assertThatThrownBy(() -> users.verifyEmail(issued.user().getId(), issued.code()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resendingInvalidatesPreviousVerificationCode() {
        var registration = users.register(
                "session@example.com", "OldPassword123", "Người trong phiên đăng ký");

        var resent = users.resendEmailVerification(registration.user().getId());
        assertThat(resent.code()).matches("\\d{6}");
        assertThatThrownBy(() -> users.verifyEmail(registration.user().getId(), registration.code()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không đúng");
        users.verifyEmail(registration.user().getId(), resent.code());

        assertThatThrownBy(() -> users.resendEmailVerification(registration.user().getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("đã được xác minh");
    }

    @Test
    void expiredVerificationCodeIsRejected() {
        var registration = users.register(
                "expired@example.com", "OldPassword123", "Người có mã hết hạn");
        registration.user().prepareEmailVerification(passwordEncoder.encode(registration.code()),
                java.time.Instant.now().minusSeconds(1));
        repository.save(registration.user());

        assertThatThrownBy(() -> users.verifyEmail(
                registration.user().getId(), registration.code()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("hết hạn");
    }

    @Test
    void passwordResetTokenIsSingleUse() {
        var registration = users.register("reset@example.com", "OldPassword123", "Người đặt lại");
        users.verifyEmail(registration.user().getId(), registration.code());
        var reset = users.requestPasswordReset("reset@example.com").orElseThrow();

        users.resetPassword(reset.token(), "NewPassword456");

        assertThat(users.authenticate("reset@example.com", "NewPassword456").getEmail())
                .isEqualTo("reset@example.com");
        assertThatThrownBy(() -> users.resetPassword(reset.token(), "AnotherPassword789"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
