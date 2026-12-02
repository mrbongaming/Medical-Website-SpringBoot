package com.example.backend.medicalrecord;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
