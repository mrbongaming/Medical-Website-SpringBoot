package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.CreateAppointmentRequest;
import com.example.backend.branch.entity.Branch;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.user.ProfileController;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentBookingServiceTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private DoctorAvailabilityService availability;
    @Mock private ProfileController profiles;
    @Mock private UserAccountRepository users;
    @Mock private FacilityAvailabilityService facilities;

    @Test
    void staffCannotBookOutsideAssignedBranch() {
        var staff = mock(UserAccount.class);
        var branch = mock(Branch.class);
        when(users.findById("staff-1")).thenReturn(Optional.of(staff));
        when(staff.isActive()).thenReturn(true);
        when(staff.getRole()).thenReturn("staff");
        when(staff.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");
        var request = new CreateAppointmentRequest("branch-2", "specialty-1", null, "package-1",
                LocalDate.now().plusDays(3), null, "self", null, "Patient", "0920000000",
                null, null, "", "patient-1");
        var jwt = Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("staff-1").claim("role", "STAFF").build();

        assertThatThrownBy(() -> new AppointmentBookingService(jdbc, availability, profiles, users, facilities)
                .book(request, jwt))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(jdbc, availability, profiles);
    }
}
