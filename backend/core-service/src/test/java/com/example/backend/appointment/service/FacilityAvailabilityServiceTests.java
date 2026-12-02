package com.example.backend.appointment.service;

import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.entity.Branch;
import com.example.backend.branch.repository.BranchRepository;
import com.example.backend.branch.service.BranchOperatingSchedule;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FacilityAvailabilityServiceTests {
    @Mock private AppointmentRepository appointments;
    @Mock private BranchRepository branches;

    @Test
    void bookingDatesExcludeClosedDaysAndDaysWithEverySlotReserved() {
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var closed = today.plusDays(1);
        var full = today.plusDays(2);
        var branch = branch(LocalTime.of(7, 30), LocalTime.of(8, 30),
                "{\"closedDates\":[\"" + closed + "\"]}");
        when(branches.findById("branch-1")).thenReturn(Optional.of(branch));
        var from = today.plusDays(1);
        var to = today.plusDays(119);
        var reservedAtStart = booking(full, LocalTime.of(7, 30));
        var reservedAtEnd = booking(full, LocalTime.of(8, 0));
        when(appointments.findReservedFacilityBookingsBetween("branch-1", from, to))
                .thenReturn(List.of(reservedAtStart, reservedAtEnd));
        when(appointments.findLivePatientBookingsBetween("patient-1", from, to))
                .thenReturn(List.of());

        var dates = service().availableDates("branch-1", "patient-1");

        assertThat(dates).doesNotContain(closed, full).contains(today.plusDays(3));
    }

    @Test
    void reviewTimesExcludeReservedSlotsAndPatientOverlaps() {
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        var branch = branch(LocalTime.of(7, 30), LocalTime.of(9, 0), "{}");
        when(branches.findById("branch-1")).thenReturn(Optional.of(branch));
        when(appointments.findReservedFacilityTimes("branch-1", date, "appointment-1"))
                .thenReturn(List.of(LocalTime.of(8, 0)));
        when(appointments.findLiveAppointmentTimes("patient-1", date, "appointment-1"))
                .thenReturn(List.of(LocalTime.of(8, 30)));

        assertThat(service().availableTimes("branch-1", date, "patient-1", "appointment-1"))
                .containsExactly(LocalTime.of(7, 30));
    }

    @Test
    void bookingDatesReportInvalidReceptionHours() {
        var branch = mock(Branch.class);
        when(branch.isActive()).thenReturn(true);
        when(branch.getServiceOpen()).thenReturn(LocalTime.of(7, 30));
        when(branch.getServiceClose()).thenReturn(LocalTime.of(7, 45));
        when(branches.findById("branch-1")).thenReturn(Optional.of(branch));

        assertThatThrownBy(() -> service().availableDates("branch-1", "patient-1"))
                .hasMessageContaining("chưa cấu hình giờ tiếp nhận hợp lệ");
    }

    @Test
    void bookingDatesReportWhenEveryWeekdayIsClosed() {
        var today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var branch = branch(LocalTime.of(7, 30), LocalTime.of(17, 0),
                "{\"closedWeekdays\":[1,2,3,4,5,6,7]}");
        when(branches.findById("branch-1")).thenReturn(Optional.of(branch));
        when(appointments.findReservedFacilityBookingsBetween(
                "branch-1", today.plusDays(1), today.plusDays(119))).thenReturn(List.of());
        when(appointments.findLivePatientBookingsBetween(
                "patient-1", today.plusDays(1), today.plusDays(119))).thenReturn(List.of());

        assertThatThrownBy(() -> service().availableDates("branch-1", "patient-1"))
                .hasMessageContaining("chưa mở lịch tiếp nhận trong 119 ngày tới");
    }

    private FacilityAvailabilityService service() {
        return new FacilityAvailabilityService(appointments, branches,
                new BranchOperatingSchedule(new ObjectMapper()));
    }

    private static Branch branch(LocalTime open, LocalTime close, String details) {
        var branch = mock(Branch.class);
        when(branch.isActive()).thenReturn(true);
        when(branch.getServiceOpen()).thenReturn(open);
        when(branch.getServiceClose()).thenReturn(close);
        when(branch.getDetails()).thenReturn(details);
        return branch;
    }

    private static Appointment booking(LocalDate date, LocalTime time) {
        var appointment = mock(Appointment.class);
        when(appointment.getAppointmentDate()).thenReturn(date);
        when(appointment.getAppointmentTime()).thenReturn(time);
        return appointment;
    }
}
