package com.example.backend.appointment.service;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.entity.Branch;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentQueryServiceTests {
    @Mock private AppointmentRepository appointments;
    @Mock private UserAccountRepository userAccounts;
    @Mock private JdbcTemplate jdbc;

    @Test
    void staffAppointmentsAreLoadedForTheStaffMembersAssignedBranch() {
        var staff = mock(UserAccount.class);
        var branch = mock(Branch.class);
        when(userAccounts.findById("staff-1")).thenReturn(Optional.of(staff));
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");
        when(staff.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");
        when(appointments.findAllForBranch("branch-1")).thenReturn(List.of());

        var result = new AppointmentQueryService(appointments, userAccounts, jdbc).forUser("staff-1", "STAFF");

        assertThat(result).isEmpty();
        verify(appointments).findAllForBranch("branch-1");
        verify(appointments, never()).findAllByBookedByIdOrderByAppointmentDateDescAppointmentTimeDesc("staff-1");
    }

    @Test
    void patientRoleFromTokenMustMatchTheAccount() {
        var staff = mock(UserAccount.class);
        when(userAccounts.findById("staff-1")).thenReturn(Optional.of(staff));
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                new AppointmentQueryService(appointments, userAccounts, jdbc).forUser("staff-1", "PATIENT"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verify(appointments, never()).findAllByBookedByIdOrderByAppointmentDateDescAppointmentTimeDesc("staff-1");
    }
}
