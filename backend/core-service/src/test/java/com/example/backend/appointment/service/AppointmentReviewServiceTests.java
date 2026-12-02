package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.branch.entity.Branch;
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
    @Mock private Jwt jwt;
    private AppointmentReviewService service;

    @BeforeEach
    void setUp() {
        service = new AppointmentReviewService(appointments, userAccounts, availability);
        when(jwt.getSubject()).thenReturn("staff-1");
        when(jwt.getClaimAsString("role")).thenReturn("STAFF");
        var reviewer = mock(UserAccount.class);
        var reviewerBranch = mock(Branch.class);
        when(userAccounts.findById("staff-1")).thenReturn(Optional.of(reviewer));
        when(reviewer.isActive()).thenReturn(true);
        when(reviewer.getRole()).thenReturn("staff");
        when(reviewer.getBranch()).thenReturn(reviewerBranch);
        when(reviewerBranch.getId()).thenReturn("branch-1");
    }

    @Test
    void approvesFacilityAppointmentAndStartsTwentyMinutePaymentHold() {
        var appointment = pendingFacilityAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(appointments.findLiveAppointmentTimes(
                "patient-1", appointment.getAppointmentDate(), "appointment-1"))
                .thenReturn(List.of());
        var time = LocalTime.of(10, 0);

        service.review("appointment-1", new AppointmentReviewRequest("confirmed", null, time), jwt);

        var expiresAt = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(appointment).approveForPayment(eq("staff-1"), any(), eq(time), expiresAt.capture());
        assertThat(Duration.between(OffsetDateTime.now(), expiresAt.getValue()).toMinutes())
                .isBetween(19L, 20L);
    }

    @Test
    void listsOnlyUnreservedFacilityTimesAndAvoidsPatientOverlap() {
        var appointment = pendingFacilityAppointment();
        var date = appointment.getAppointmentDate();
        when(appointments.findById("appointment-1")).thenReturn(Optional.of(appointment));
        when(appointments.findReservedFacilityTimes("branch-1", date, "appointment-1"))
                .thenReturn(List.of(LocalTime.of(10, 0)));
        when(appointments.findLiveAppointmentTimes("patient-1", date, "appointment-1"))
                .thenReturn(List.of(LocalTime.of(11, 0)));

        var times = service.availableFacilityTimes("appointment-1", jwt);

        assertThat(times).contains(LocalTime.of(7, 30), LocalTime.of(9, 30), LocalTime.of(10, 30))
                .doesNotContain(LocalTime.of(10, 0), LocalTime.of(11, 0), LocalTime.of(17, 0));
    }

    @Test
    void refusesFacilityTimeThatBecameReservedBeforeApproval() {
        var appointment = pendingFacilityAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));
        when(appointments.findReservedFacilityTimes(
                "branch-1", appointment.getAppointmentDate(), "appointment-1"))
                .thenReturn(List.of(LocalTime.of(10, 0)));

        assertThatThrownBy(() -> service.review("appointment-1",
                new AppointmentReviewRequest("confirmed", null, LocalTime.of(10, 0)), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Khung giờ tiếp nhận không còn khả dụng");
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void rejectsAppointmentWhenReasonIsMissing() {
        var appointment = pendingAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> service.review(
                "appointment-1", new AppointmentReviewRequest("rejected", "  ", null), jwt))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Vui lòng nhập lý do từ chối");
    }

    @Test
    void rejectsUnpaidAppointmentAndTrimsTheReason() {
        var appointment = pendingAppointment();
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        service.review(
                "appointment-1",
                new AppointmentReviewRequest("rejected", "  Không đủ hồ sơ  ", null),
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

        service.review("appointment-1", new AppointmentReviewRequest("confirmed", null, null), jwt);

        verify(appointment).confirmAppointment(eq("staff-1"), any(), eq(null));
        verify(appointment, never()).approveForPayment(any(), any(), any(), any());
    }

    @Test
    void doesNotReviewAppointmentAlreadyAwaitingPayment() {
        var appointment = pendingAppointment();
        when(appointment.getStatus()).thenReturn("awaiting_payment");
        when(appointments.findByIdForUpdate("appointment-1")).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> service.review(
                "appointment-1", new AppointmentReviewRequest("rejected", "Không đủ hồ sơ", null), jwt))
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

    private Appointment pendingFacilityAppointment() {
        var appointment = pendingAppointment();
        var patient = mock(UserAccount.class);
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        when(appointment.getBookingMode()).thenReturn("facility");
        when(appointment.getId()).thenReturn("appointment-1");
        when(appointment.getBookedBy()).thenReturn(patient);
        when(appointment.getAppointmentDate()).thenReturn(date);
        when(patient.getId()).thenReturn("patient-1");
        when(appointment.getBranch().getServiceOpen()).thenReturn(LocalTime.of(7, 30));
        when(appointment.getBranch().getServiceClose()).thenReturn(LocalTime.of(17, 0));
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
