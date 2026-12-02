package com.example.backend.user.repository;

import com.example.backend.user.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserAccountRepository extends JpaRepository<UserAccount, String> {
    Optional<UserAccount> findByPhoneAndRoleAndActiveTrue(String phone, String role);

    @Transactional
    @Modifying
    @Query(value = """
            insert into user_accounts (id, name, role, phone, active, version)
            values (:id, :name, :role, null, true, 0)
            on duplicate key update id = id
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") String id,
            @Param("name") String name,
            @Param("role") String role);
}
