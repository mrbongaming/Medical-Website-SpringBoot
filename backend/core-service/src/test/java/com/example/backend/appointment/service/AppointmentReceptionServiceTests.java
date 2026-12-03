package com.example.backend.appointment.service;

import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.entity.Branch;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentReceptionServiceTests {
    @Mock AppointmentRepository appointments;
    @Mock UserAccountRepository users;
    @Mock JdbcTemplate jdbc;
    @Mock Jwt jwt;
    private AppointmentReceptionService service;
    private UserAccount staff;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        service = new AppointmentReceptionService(appointments, users, jdbc);
        staff = mock(UserAccount.class);
        appointment = mock(Appointment.class);
        var staffBranch = mock(Branch.class);
        var appointmentBranch = mock(Branch.class);
        when(jwt.getSubject()).thenReturn("staff-1");
        when(jwt.getClaimAsString("role")).thenReturn("STAFF");
        when(users.findById("staff-1")).thenReturn(Optional.of(staff));
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(staff.getBranch()).thenReturn(staffBranch);
        when(appointment.getBranch()).thenReturn(appointmentBranch);
        when(staffBranch.getId()).thenReturn("branch-1");
        when(appointmentBranch.getId()).thenReturn("branch-1");
    }

    @Test
    void receivesConfirmedAppointmentOnVisitDate() {
        when(appointment.getStatus()).thenReturn("confirmed");
        when(appointment.getAppointmentDate()).thenReturn(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        when(staff.getId()).thenReturn("staff-1");
        when(jdbc.queryForObject(any(String.class), eq(Integer.class), eq("appointment-1")))
                .thenReturn(0);

        service.receive("appointment-1", jwt);

        verify(jdbc).update(any(String.class), eq("appointment-1"),
                eq("{\"status\":\"none\"}"), eq("{}"), any(), eq("staff-1"));
    }

    @Test
    void rejectsAppointmentFromAnotherBranch() {
        when(appointment.getBranch().getId()).thenReturn("branch-2");

        assertThatThrownBy(() -> service.receive("appointment-1", jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Không có quyền tiếp nhận tại cơ sở này");
        verify(jdbc, never()).update(any(String.class), any(), any());
    }

    @Test
    void rejectsAppointmentBeforeVisitDate() {
        when(appointment.getStatus()).thenReturn("confirmed");
        when(appointment.getAppointmentDate()).thenReturn(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1));

        assertThatThrownBy(() -> service.receive("appointment-1", jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("trong ngày khám");
    }
}
