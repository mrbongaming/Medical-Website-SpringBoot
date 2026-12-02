package com.example.backend.appointment.service;

import com.example.backend.branch.entity.Branch;
import com.example.backend.department.entity.Department;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.schedule.DoctorScheduleResponse;
import com.example.backend.specialty.entity.Specialty;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoExaminationServiceTests {
    @Mock private UserAccountRepository users;
    @Mock private DoctorRepository doctors;
    @Mock private DoctorAvailabilityService availability;
    @Mock private JdbcTemplate jdbc;

    @Test
    void noFreeSlotDoesNotCreatePatientOrAppointment() {
        givenDoctor(false);
        when(availability.preview()).thenReturn(List.of());

        assertThatThrownBy(() -> service().create(token()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
        verifyNoInteractions(jdbc);
    }

    @Test
    void freeSlotCreatesPatientAppointmentDraftRecordAndReceptionBill() {
        givenDoctor(true);
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(availability.preview()).thenReturn(List.of(new DoctorScheduleResponse(
                "preview", "branch-1", "doctor-1", today, List.of(LocalTime.of(10, 0)))));

        var appointmentId = service().create(token());

        assertThat(appointmentId).startsWith("AT-DEMO-");
        verify(jdbc, times(5)).update(anyString(), any(Object[].class));
    }

    private void givenDoctor(boolean createsRows) {
        var account = mock(UserAccount.class);
        var doctor = mock(Doctor.class);
        var branch = mock(Branch.class);
        var department = mock(Department.class);
        var specialty = mock(Specialty.class);
        when(users.findById("doctor-user-1")).thenReturn(Optional.of(account));
        when(account.isActive()).thenReturn(true);
        when(account.getRole()).thenReturn("doctor");
        when(account.getDoctor()).thenReturn(doctor);
        when(doctor.getId()).thenReturn("doctor-1");
        when(doctor.getBranch()).thenReturn(branch);
        if (createsRows) when(doctor.getDepartment()).thenReturn(department);
        when(doctor.getSpecialty()).thenReturn(specialty);
        when(branch.getId()).thenReturn("branch-1");
        if (createsRows) when(department.getId()).thenReturn("department-1");
        when(specialty.getId()).thenReturn("specialty-1");
        when(doctors.findActiveForBooking("doctor-1", "branch-1", "specialty-1"))
                .thenReturn(Optional.of(doctor));
        if (createsRows) when(account.getId()).thenReturn("doctor-user-1");
    }

    private DemoExaminationService service() {
        return new DemoExaminationService(users, doctors, availability, jdbc);
    }

    private Jwt token() {
        return Jwt.withTokenValue("test")
                .header("alg", "none")
                .subject("doctor-user-1")
                .claim("role", "DOCTOR")
                .build();
    }
}
