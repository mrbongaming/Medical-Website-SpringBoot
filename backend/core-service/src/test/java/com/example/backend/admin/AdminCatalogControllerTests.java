package com.example.backend.admin;

import com.example.backend.branch.entity.Branch;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

class AdminCatalogControllerTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final UserAccountRepository accounts = mock(UserAccountRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final AdminCatalogController controller = new AdminCatalogController(
            jdbc, accounts, audit, mock(ObjectMapper.class));

    @Test
    void staffCannotReadCatalog() {
        var staff = mock(UserAccount.class);
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");
        when(accounts.findById("staff-1")).thenReturn(Optional.of(staff));

        assertThatThrownBy(() -> controller.all(jwt("staff-1", "STAFF")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void branchAdminCannotCreateGlobalSpecialty() {
        var admin = mock(UserAccount.class);
        var branch = mock(Branch.class);
        when(admin.isActive()).thenReturn(true);
        when(admin.getRole()).thenReturn("branchAdmin");
        when(admin.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");
        when(accounts.findById("admin-1")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> controller.create(jwt("admin-1", "BRANCH_ADMIN"),
                "specialties", Map.of("name", "Chuyên khoa mới")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void superAdminCreatesBranchAndRecordsAudit() throws Exception {
        superAdmin();
        var values = Map.<String, Object>of(
                "name", "Cơ sở mới", "address", "1 Đường A", "phone", "0901234567",
                "serviceHours", Map.of("open", "08:00", "close", "17:00"), "active", true);
        var result = controller.create(jwt("root", "SUPER_ADMIN"), "branches", values);

        verify(jdbc).update(anyString(), eq(result.get("id")), eq(result.get("id")),
                eq("Cơ sở mới"), eq("1 Đường A"), eq("0901234567"),
                any(), any(), any(), eq("08:00"), eq("17:00"), eq(true), eq(true), any());
        verify(audit).record(any(), eq("save"), eq("catalog"), eq("branches"),
                eq(result.get("id")), eq(result.get("id")), anyString());
    }

    @Test
    void superAdminUpdatesSpecialty() {
        superAdmin();
        when(jdbc.queryForList("select * from specialties where id = ?", "specialty-1"))
                .thenReturn(java.util.List.of(Map.of("id", "specialty-1", "name", "Cũ", "active", true)));

        var result = controller.update(jwt("root", "SUPER_ADMIN"), "specialties",
                "specialty-1", Map.of("name", "Tim mạch", "active", true));

        org.assertj.core.api.Assertions.assertThat(result.get("id")).isEqualTo("specialty-1");
        verify(jdbc).update("update specialties set name = ?, active = ? where id = ?",
                "Tim mạch", true, "specialty-1");
        verify(audit).record(any(), eq("save"), eq("catalog"), eq("specialties"),
                eq("specialty-1"), eq(null), anyString());
    }

    @Test
    void branchAdminCreatesScheduleOnlyForOwnBranch() {
        branchAdmin();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any()))
                .thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(), any()))
                .thenReturn(1);
        var values = Map.<String, Object>of(
                "branchId", "branch-1", "doctorId", "doctor-1", "weekdays", java.util.List.of(1, 3),
                "startTime", "08:00", "endTime", "12:00", "slotMinutes", 30, "active", true);

        var result = controller.create(jwt("admin-1", "BRANCH_ADMIN"), "schedules", values);

        org.assertj.core.api.Assertions.assertThat(result.get("id")).isNotBlank();
        verify(audit).record(any(), eq("save"), eq("catalog"), eq("schedules"),
                eq(result.get("id")), eq("branch-1"), anyString());
    }

    @Test
    void branchAdminCannotCreateScheduleAtAnotherBranch() {
        branchAdmin();
        assertThatThrownBy(() -> controller.create(jwt("admin-1", "BRANCH_ADMIN"),
                "schedules", Map.of("branchId", "branch-2", "doctorId", "doctor-1")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        verifyNoInteractions(jdbc, audit);
    }

    private void superAdmin() {
        var admin = mock(UserAccount.class);
        when(admin.isActive()).thenReturn(true);
        when(admin.getRole()).thenReturn("superAdmin");
        when(accounts.findById("root")).thenReturn(Optional.of(admin));
    }

    private void branchAdmin() {
        var admin = mock(UserAccount.class);
        var branch = mock(Branch.class);
        when(admin.isActive()).thenReturn(true);
        when(admin.getRole()).thenReturn("branchAdmin");
        when(admin.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");
        when(accounts.findById("admin-1")).thenReturn(Optional.of(admin));
    }

    private static Jwt jwt(String subject, String role) {
        return Jwt.withTokenValue("token").header("alg", "HS256")
                .subject(subject).claim("role", role).claim("name", "Tester").build();
    }
}
