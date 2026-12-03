package com.example.backend.admin;

import com.example.backend.branch.entity.Branch;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminControllerTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final UserAccountRepository accounts = mock(UserAccountRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final AdminController controller = new AdminController(jdbc, accounts, audit);

    @Test
    void staffCannotReadManagedUsers() {
        var staff = mock(UserAccount.class);
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");
        when(accounts.findById("staff-1")).thenReturn(Optional.of(staff));

        assertThatThrownBy(() -> controller.users(jwt("staff-1", "STAFF")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void branchAdminCannotCreateAnotherBranchAdmin() {
        var admin = mock(UserAccount.class);
        var branch = mock(Branch.class);
        when(admin.isActive()).thenReturn(true);
        when(admin.getRole()).thenReturn("branchAdmin");
        when(admin.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");
        when(accounts.findById("admin-1")).thenReturn(Optional.of(admin));

        var input = new AdminController.UserInput("New admin", "new@example.com",
                "Password123", "0901234567", "branch-1", "branchAdmin", true);
        assertThatThrownBy(() -> controller.create(jwt("admin-1", "BRANCH_ADMIN"), input))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        verifyNoInteractions(jdbc, audit);
    }

    private static Jwt jwt(String subject, String role) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject(subject).claim("role", role).claim("name", "Tester").build();
    }
}
