package com.antam.auth.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth-user-service;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class UserServiceTests {
    @Autowired private UserService users;

    @Test
    void localAccountMustVerifyEmailBeforeLogin() {
        var issued = users.register("verify@example.com", "OldPassword123", "Người kiểm thử");

        assertThatThrownBy(() -> users.authenticate("verify@example.com", "OldPassword123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("chưa được xác minh");

        users.verifyEmail(issued.verificationToken());

        assertThat(users.authenticate("verify@example.com", "OldPassword123").isEmailVerified())
                .isTrue();
        assertThatThrownBy(() -> users.verifyEmail(issued.verificationToken()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verificationCanOnlyBeResentWithActiveRegistrationSession() {
        var registration = users.register(
                "session@example.com", "OldPassword123", "Người trong phiên đăng ký");

        var resent = users.resendEmailVerification(registration.registrationToken());
        users.verifyEmail(resent.token());

        assertThatThrownBy(() -> users.resendEmailVerification(registration.registrationToken()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Phiên đăng ký");
    }

    @Test
    void passwordResetTokenIsSingleUse() {
        var registration = users.register("reset@example.com", "OldPassword123", "Người đặt lại");
        users.verifyEmail(registration.verificationToken());
        var reset = users.requestPasswordReset("reset@example.com").orElseThrow();

        users.resetPassword(reset.token(), "NewPassword456");

        assertThat(users.authenticate("reset@example.com", "NewPassword456").getEmail())
                .isEqualTo("reset@example.com");
        assertThatThrownBy(() -> users.resetPassword(reset.token(), "AnotherPassword789"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
