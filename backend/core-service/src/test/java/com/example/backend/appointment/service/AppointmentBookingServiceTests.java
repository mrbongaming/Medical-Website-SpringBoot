package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.CreateAppointmentRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.entity.AppointmentRecipient;
import com.example.backend.appointment.repository.AppointmentRecipientRepository;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.entity.Branch;
import com.example.backend.branch.repository.BranchRepository;
import com.example.backend.department.entity.Department;
import com.example.backend.department.repository.DepartmentRepository;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.exampackage.repository.ExamPackageRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.schedule.DoctorScheduleResponse;
import com.example.backend.specialty.entity.Specialty;
import com.example.backend.specialty.repository.SpecialtyRepository;
import com.example.backend.user.ProfileController;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentBookingServiceTests {
    @Mock private DoctorAvailabilityService availability;
    @Mock private ProfileController profiles;
    @Mock private UserAccountRepository users;
    @Mock private FacilityAvailabilityService facilities;
    @Mock private BranchRepository branches;
    @Mock private DepartmentRepository departments;
    @Mock private SpecialtyRepository specialties;
    @Mock private ExamPackageRepository packages;
    @Mock private DoctorRepository doctors;
    @Mock private AppointmentRepository appointments;
    @Mock private AppointmentRecipientRepository recipients;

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

        assertThatThrownBy(() -> service().book(request, jwt))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(
                availability, profiles, facilities, branches, departments, specialties,
                packages, doctors, appointments, recipients);
    }

    @Test
    void persistsDoctorBookingAndRecipientThroughJpaRepositories() {
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(3);
        var time = LocalTime.of(9, 0);
        var request = new CreateAppointmentRequest(
                "branch-1", "specialty-1", "doctor-1", null, date, time,
                "self", null, "Patient", "0920000000", null, null, "", null);
        var jwt = Jwt.withTokenValue("token").header("alg", "HS256")
                .subject("patient-1").claim("role", "PATIENT").claim("name", "Patient").build();
        var patient = mock(UserAccount.class);
        var branch = mock(Branch.class);
        var department = mock(Department.class);
        var specialty = mock(Specialty.class);
        var doctor = mock(Doctor.class);
        when(branches.findByIdAndActiveTrue("branch-1")).thenReturn(Optional.of(branch));
        when(departments.findFirstByBranch_IdAndSpecialty_IdAndActiveTrue("branch-1", "specialty-1"))
                .thenReturn(Optional.of(department));
        when(specialties.findByIdAndActiveTrue("specialty-1")).thenReturn(Optional.of(specialty));
        when(specialty.getName()).thenReturn("Cardiology");
        when(doctors.findActiveForBooking("doctor-1", "branch-1", "specialty-1"))
                .thenReturn(Optional.of(doctor));
        when(doctor.getPrice()).thenReturn(new BigDecimal("120000"));
        when(availability.preview()).thenReturn(List.of(
                new DoctorScheduleResponse("slot-1", "branch-1", "doctor-1", date, List.of(time))));
        when(users.findById("patient-1")).thenReturn(Optional.of(patient));
        when(appointments.saveAndFlush(any(Appointment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(recipients.save(any(AppointmentRecipient.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service().book(request, jwt);

        var appointmentCaptor = org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).saveAndFlush(appointmentCaptor.capture());
        assertThat(appointmentCaptor.getValue().getBookedBy()).isSameAs(patient);
        assertThat(appointmentCaptor.getValue().getBranch()).isSameAs(branch);
        assertThat(appointmentCaptor.getValue().getDoctor()).isSameAs(doctor);
        assertThat(appointmentCaptor.getValue().getStatus()).isEqualTo("pending");
        assertThat(appointmentCaptor.getValue().getPaymentStatus()).isEqualTo("not_due");
        assertThat(appointmentCaptor.getValue().getQuotedPrice()).isEqualTo(new BigDecimal("120000"));

        var recipientCaptor = org.mockito.ArgumentCaptor.forClass(AppointmentRecipient.class);
        verify(recipients).save(recipientCaptor.capture());
        assertThat(recipientCaptor.getValue().getRecipientType()).isEqualTo("self");
        assertThat(recipientCaptor.getValue().getFullName()).isEqualTo("Patient");
        assertThat(recipientCaptor.getValue().getPhone()).isEqualTo("0920000000");
    }

    private AppointmentBookingService service() {
        return new AppointmentBookingService(
                availability, profiles, users, facilities, branches, departments,
                specialties, packages, doctors, appointments, recipients);
    }
}
