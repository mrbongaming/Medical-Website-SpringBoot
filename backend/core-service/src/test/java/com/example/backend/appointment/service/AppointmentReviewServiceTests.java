package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.branch.entity.Branch;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.doctor.repository.DoctorRepository;
import com.example.backend.notification.NotificationOutboxWriter;
import com.example.backend.schedule.DoctorScheduleResponse;
import com.example.backend.specialty.entity.Specialty;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentReviewServiceTests {
    @Mock private AppointmentRepository appointments;
    @Mock private UserAccountRepository userAccounts;
    @Mock private DoctorAvailabilityService availability;
    @Mock private FacilityAvailabilityService facilities;
    @Mock private DoctorRepository doctors;
    @Mock private NotificationOutboxWriter notifications;
    @Mock private Jwt jwt;
    private AppointmentReviewService service;
    private UserAccount reviewer;

    @BeforeEach
    void setUp() {
        service = new AppointmentReviewService(
                appointments, userAccounts, availability, facilities, doctors, notifications);
        when(jwt.getSubject()).thenReturn("staff-1");
        when(jwt.getClaimAsString("role")).thenReturn("STAFF");
        reviewer = mock(UserAccount.class);
        var reviewerBranch = mock(Branch.class);
        when(userAccounts.findById("staff-1")).thenReturn(Optional.of(reviewer));
        when(reviewer.isActive()).thenReturn(true);
        org.mockito.Mockito.lenient().when(reviewer.getRole()).thenReturn("staff");
        org.mockito.Mockito.lenient().when(reviewer.getBranch()).thenReturn(reviewerBranch);
        org.mockito.Mockito.lenient().when(reviewerBranch.getId()).thenReturn("branch-1");
    }

    @Test
    void approvesFacilityAppointmentAndStartsTwentyMinutePaymentHold() {
        var appointment = pendingFacilityAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        var time = LocalTime.of(10, 0);
        when(appointment.getAppointmentTime()).thenReturn(time);
        when(facilities.availableTimes("branch-1", appointment.getAppointmentDate(),
                "patient-1", "appointment-1")).thenReturn(List.of(time));
        var doctor = mock(Doctor.class);
        when(doctors.findActiveForBooking("doctor-1", "branch-1", "specialty-1"))
                .thenReturn(Optional.of(doctor));
        var date = appointment.getAppointmentDate();
        when(availability.preview()).thenReturn(List.of(new DoctorScheduleResponse(
                "preview-1", "branch-1", "doctor-1", date, List.of(time))));

        service.review("appointment-1", new AppointmentReviewRequest("confirmed", null, time, "doctor-1"), jwt);

        verify(appointment).assignDoctor(doctor);
        var expiresAt = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(appointment).approveForPayment(eq("staff-1"), any(), eq(time), expiresAt.capture());
        verify(notifications).appointmentConfirmed(
                "patient-1", "Patient Name", "appointment-1", date + " lúc " + time);
        assertThat(Duration.between(OffsetDateTime.now(), expiresAt.getValue()).toMinutes())
                .isBetween(19L, 20L);
    }

    @Test
    void refusesFacilityTimeThatBecameReservedBeforeApproval() {
        var appointment = pendingFacilityAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(facilities.availableTimes("branch-1", appointment.getAppointmentDate(),
                "patient-1", "appointment-1")).thenReturn(List.of());

        assertThatThrownBy(() -> service.review("appointment-1",
                new AppointmentReviewRequest("confirmed", null, LocalTime.of(10, 0), "doctor-1"), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Khung giờ tiếp nhận không còn khả dụng");
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void requiresDoctorWhenApprovingFacilityAppointment() {
        var appointment = pendingFacilityAppointment();
        var time = LocalTime.of(10, 0);
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(facilities.availableTimes("branch-1", appointment.getAppointmentDate(),
                "patient-1", "appointment-1")).thenReturn(List.of(time));

        assertThatThrownBy(() -> service.review("appointment-1",
                new AppointmentReviewRequest("confirmed", null, time, null), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Cần chọn bác sĩ");
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void refusesDoctorWhoseSlotBecameUnavailable() {
        var appointment = pendingFacilityAppointment();
        var time = LocalTime.of(10, 0);
        var doctor = mock(Doctor.class);
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(facilities.availableTimes("branch-1", appointment.getAppointmentDate(),
                "patient-1", "appointment-1")).thenReturn(List.of(time));
        when(doctors.findActiveForBooking("doctor-1", "branch-1", "specialty-1"))
                .thenReturn(Optional.of(doctor));
        when(availability.preview()).thenReturn(List.of());

        assertThatThrownBy(() -> service.review("appointment-1",
                new AppointmentReviewRequest("confirmed", null, time, "doctor-1"), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bác sĩ không còn trống");
        verify(appointment, never()).assignDoctor(any());
    }

    @Test
    void rejectsAppointmentWhenReasonIsMissing() {
        var appointment = pendingAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> service.review(
                "appointment-1", new AppointmentReviewRequest("rejected", "  ", null, null), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Vui lòng nhập lý do từ chối");
    }

    @Test
    void rejectsUnpaidAppointmentAndTrimsTheReason() {
        var appointment = pendingAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        service.review(
                "appointment-1",
                new AppointmentReviewRequest("rejected", "  Không đủ hồ sơ  ", null, null),
                jwt);

        verify(appointment).rejectAppointment(eq("staff-1"), any(), eq("Không đủ hồ sơ"));
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void previouslyPaidAppointmentCanStillBeConfirmed() {
        var appointment = pendingAppointment();
        when(appointment.getPaymentStatus()).thenReturn("paid");
        when(appointment.getAppointmentDate())
                .thenReturn(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2));
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        service.review("appointment-1", new AppointmentReviewRequest("confirmed", null, null, null), jwt);

        verify(appointment).confirmAppointment(eq("staff-1"), any(), eq(null));
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void doesNotReviewAppointmentAlreadyAwaitingPayment() {
        var appointment = pendingAppointment();
        when(appointment.getStatus()).thenReturn("awaiting_payment");
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> service.review(
                "appointment-1", new AppointmentReviewRequest("rejected", "Không đủ hồ sơ", null, null), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("chờ nhân viên xác nhận");
    }

    @Test
    void staffCanCancelFutureAppointmentAtAssignedBranch() {
        var appointment = pendingAppointment();
        when(appointment.getAppointmentDate())
                .thenReturn(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2));
        when(appointment.getAppointmentTime()).thenReturn(LocalTime.of(9, 0));
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        service.cancel("appointment-1", "  Khách đổi lịch  ", jwt);

        verify(appointment).cancel("Khách đổi lịch");
    }

    @Test
    void repeatedPatientCancellationIsSuccessfulWithoutChangingAppointmentAgain() {
        var appointment = mock(Appointment.class);
        when(jwt.getClaimAsString("role")).thenReturn("PATIENT");
        when(reviewer.getRole()).thenReturn("patient");
        when(appointment.getBookedBy()).thenReturn(reviewer);
        when(reviewer.getId()).thenReturn("staff-1");
        when(appointment.getStatus()).thenReturn("cancelled");
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        service.cancel("appointment-1", "", jwt);

        verify(appointment, never()).cancel(any());
    }

    private Appointment pendingFacilityAppointment() {
        var appointment = pendingAppointment();
        var patient = mock(UserAccount.class);
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        when(appointment.getBookingMode()).thenReturn("facility");
        when(appointment.getId()).thenReturn("appointment-1");
        when(appointment.getBookedBy()).thenReturn(patient);
        when(appointment.getAppointmentDate()).thenReturn(date);
        when(patient.getId()).thenReturn("patient-1");
        org.mockito.Mockito.lenient().when(patient.getName()).thenReturn("Patient Name");
        var specialty = mock(Specialty.class);
        org.mockito.Mockito.lenient().when(appointment.getSpecialty()).thenReturn(specialty);
        org.mockito.Mockito.lenient().when(specialty.getId()).thenReturn("specialty-1");
        return appointment;
    }

    private Appointment pendingAppointment() {
        var appointment = mock(Appointment.class);
        var appointmentBranch = mock(Branch.class);
        when(appointment.getStatus()).thenReturn("pending");
        org.mockito.Mockito.lenient().when(appointment.getPaymentStatus()).thenReturn("not_due");
        when(appointment.getBranch()).thenReturn(appointmentBranch);
        when(appointmentBranch.getId()).thenReturn("branch-1");
        return appointment;
    }
}
