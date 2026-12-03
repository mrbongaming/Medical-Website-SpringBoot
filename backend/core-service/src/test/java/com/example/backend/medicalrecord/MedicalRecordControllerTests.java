package com.example.backend.medicalrecord;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.branch.entity.Branch;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.Optional;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicalRecordControllerTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private UserAccountRepository users;
    @Mock private AppointmentRepository appointments;

    @Test
    void forgedDoctorRoleCannotReadPatientRecords() {
        var patient = mock(UserAccount.class);
        when(users.findById("patient-1")).thenReturn(Optional.of(patient));
        when(patient.isActive()).thenReturn(true);
        when(patient.getRole()).thenReturn("patient");
        var jwt = token("patient-1", "DOCTOR");

        assertThatThrownBy(() -> controller().forCurrentUser(jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        verifyNoInteractions(jdbc, appointments);
    }

    @Test
    void patientCannotSaveMedicalRecord() {
        var patient = mock(UserAccount.class);
        when(users.findById("patient-1")).thenReturn(Optional.of(patient));
        when(patient.isActive()).thenReturn(true);
        when(patient.getRole()).thenReturn("patient");
        var jwt = token("patient-1", "PATIENT");

        assertThatThrownBy(() -> controller().save("appointment-1",
                new MedicalRecordController.SaveRecordRequest("symptoms", "diagnosis", "", null, true), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403");
        verifyNoInteractions(jdbc, appointments);
    }

    @Test
    void createsRecordWhenDoctorSavesFirstExamination() {
        var appointment = receivedAppointment();
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.contains("received_at is not null"),
                org.mockito.ArgumentMatchers.eq(Integer.class),
                org.mockito.ArgumentMatchers.eq("appointment-1"))).thenReturn(1);
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.contains("from medical_records where"),
                org.mockito.ArgumentMatchers.eq(Integer.class),
                org.mockito.ArgumentMatchers.eq("appointment-1"))).thenReturn(0);
        var input = new MedicalRecordController.SaveRecordRequest("Triệu chứng", "Chẩn đoán", "Ghi chú", null, true);

        controller().save("appointment-1", input, token("doctor-user", "DOCTOR"));

        var inserts = mockingDetails(jdbc).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("update")
                        && call.getArgument(0).toString().contains("insert into medical_records"))
                .toList();
        assertThat(inserts).hasSize(1);
        assertThat(inserts.getFirst().getArguments()).contains("appointment-1", "patient-1",
                "branch-1", "doctor-1", appointment.getAppointmentDate(), "Triệu chứng", "Chẩn đoán", true);
        assertThat(mockingDetails(jdbc).getInvocations().stream()
                .anyMatch(call -> call.getMethod().getName().equals("update")
                        && call.getArgument(0).toString().contains("update appointments set status = 'completed'")))
                .isTrue();
    }

    @Test
    void doesNotOverwriteAnExistingFinalizedRecord() {
        receivedAppointment();
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.contains("received_at is not null"),
                org.mockito.ArgumentMatchers.eq(Integer.class),
                org.mockito.ArgumentMatchers.eq("appointment-1"))).thenReturn(1);
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.contains("from medical_records where"),
                org.mockito.ArgumentMatchers.eq(Integer.class),
                org.mockito.ArgumentMatchers.eq("appointment-1"))).thenReturn(1);

        assertThatThrownBy(() -> controller().save("appointment-1",
                new MedicalRecordController.SaveRecordRequest("Triệu chứng", "Chẩn đoán", "", null, true),
                token("doctor-user", "DOCTOR")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Hồ sơ đã hoàn tất");
        assertThat(mockingDetails(jdbc).getInvocations().stream()
                .noneMatch(call -> call.getMethod().getName().equals("update")
                        && call.getArgument(0).toString().contains("insert into medical_records")))
                .isTrue();
    }

    private Appointment receivedAppointment() {
        var account = mock(UserAccount.class);
        var doctor = mock(Doctor.class);
        var patient = mock(UserAccount.class);
        var branch = mock(Branch.class);
        var appointment = mock(Appointment.class);
        when(users.findById("doctor-user")).thenReturn(Optional.of(account));
        when(account.isActive()).thenReturn(true);
        when(account.getRole()).thenReturn("doctor");
        when(account.getDoctor()).thenReturn(doctor);
        when(doctor.getId()).thenReturn("doctor-1");
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(appointment.getDoctor()).thenReturn(doctor);
        when(appointment.getStatus()).thenReturn("confirmed");
        org.mockito.Mockito.lenient().when(appointment.getBookedBy()).thenReturn(patient);
        org.mockito.Mockito.lenient().when(patient.getId()).thenReturn("patient-1");
        org.mockito.Mockito.lenient().when(appointment.getBranch()).thenReturn(branch);
        org.mockito.Mockito.lenient().when(branch.getId()).thenReturn("branch-1");
        org.mockito.Mockito.lenient().when(appointment.getAppointmentDate()).thenReturn(LocalDate.of(2026, 12, 3));
        return appointment;
    }

    private MedicalRecordController controller() {
        return new MedicalRecordController(jdbc, users, appointments);
    }

    private Jwt token(String subject, String role) {
        return Jwt.withTokenValue("test")
                .header("alg", "none")
                .subject(subject)
                .claim("role", role)
                .build();
    }
}
