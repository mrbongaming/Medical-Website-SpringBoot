package com.antam.auth.user;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
class AuthUserRepositoryTests {
    @Autowired private AuthUserRepository users;

    @Test
    void findsEmailIgnoringCaseAndNeverMatchesAnotherAccount() {
        users.saveAndFlush(new AuthUser("patient-1", "patient@example.com", "hash",
                "Patient", "LOCAL", null, null));

        assertThat(users.findByEmailIgnoreCase("PATIENT@EXAMPLE.COM"))
                .get().extracting(AuthUser::getId).isEqualTo("patient-1");
        assertThat(users.findByEmailIgnoreCase("other@example.com")).isEmpty();
    }

    @Test
    void findsOnlyAccountWithMatchingResetTokenHash() {
        var user = new AuthUser("patient-2", "reset@example.com", "hash",
                "Patient", "LOCAL", null, null);
        user.preparePasswordReset("token-hash", Instant.now().plusSeconds(300));
        users.saveAndFlush(user);

        assertThat(users.findByPasswordResetTokenHash("token-hash"))
                .get().extracting(AuthUser::getId).isEqualTo("patient-2");
        assertThat(users.findByPasswordResetTokenHash("wrong-hash")).isEmpty();
    }
}
