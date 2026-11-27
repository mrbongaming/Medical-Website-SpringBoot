package com.antam.auth.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthUserRepository extends JpaRepository<AuthUser, String> {
    Optional<AuthUser> findByEmailIgnoreCase(String email);
    Optional<AuthUser> findByEmailVerificationTokenHash(String tokenHash);
    Optional<AuthUser> findByRegistrationSessionTokenHash(String tokenHash);
    Optional<AuthUser> findByPasswordResetTokenHash(String tokenHash);
}
