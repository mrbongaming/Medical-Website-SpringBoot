package com.example.backend.user.repository;

import com.example.backend.user.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, String> {
    Optional<UserAccount> findByPhoneAndRoleAndActiveTrue(String phone, String role);
}
