package com.example.backend.appointment.service;

import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.branch.entity.Branch;
import com.example.backend.branch.repository.BranchRepository;
import com.example.backend.branch.service.BranchOperatingSchedule;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FacilityAvailabilityService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int SLOT_MINUTES = 30;
    private static final int PAYMENT_MINUTES = 20;

    private final AppointmentRepository appointments;
    private final BranchRepository branches;
    private final BranchOperatingSchedule operatingSchedule;

    public FacilityAvailabilityService(AppointmentRepository appointments, BranchRepository branches,
            BranchOperatingSchedule operatingSchedule) {
        this.appointments = appointments;
        this.branches = branches;
        this.operatingSchedule = operatingSchedule;
    }

    @Transactional(readOnly = true)
    public List<LocalTime> availableTimes(String branchId, LocalDate date, String patientId,
            String excludedAppointmentId) {
        Branch branch = branch(branchId);
        if (!operatingSchedule.isOpen(branch, date)) return List.of();
        var reserved = appointments.findReservedFacilityTimes(branchId, date, excludedAppointmentId);
        var patientTimes = appointments.findLiveAppointmentTimes(patientId, date, excludedAppointmentId);
        return slots(branch, date, reserved, patientTimes);
    }

    @Transactional(readOnly = true)
    public List<LocalDate> availableDates(String branchId, String patientId) {
        Branch branch = branch(branchId);
        if (!branch.isActive() || branch.getServiceOpen() == null || branch.getServiceClose() == null
                || Duration.between(branch.getServiceOpen(), branch.getServiceClose()).toMinutes() < SLOT_MINUTES) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cơ sở chưa cấu hình giờ tiếp nhận hợp lệ.");
        }
        var from = LocalDate.now(ZONE).plusDays(1);
        var to = from.plusDays(118);
        var reserved = byDate(appointments.findReservedFacilityBookingsBetween(branchId, from, to));
        var patientTimes = byDate(appointments.findLivePatientBookingsBetween(patientId, from, to));
        var dates = new ArrayList<LocalDate>();
        boolean hasOpenDay = false;
        for (var date = from; !date.isAfter(to); date = date.plusDays(1)) {
            if (!operatingSchedule.isOpen(branch, date)) continue;
            hasOpenDay = true;
            if (!slots(branch, date, reserved.getOrDefault(date, List.of()),
                    patientTimes.getOrDefault(date, List.of())).isEmpty()) {
                dates.add(date);
            }
        }
        if (!hasOpenDay) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cơ sở chưa mở lịch tiếp nhận trong 119 ngày tới.");
        }
        return dates;
    }

    private Branch branch(String id) {
        return branches.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cơ sở."));
    }

    private static Map<LocalDate, List<LocalTime>> byDate(List<Appointment> rows) {
        return rows.stream().collect(Collectors.groupingBy(Appointment::getAppointmentDate,
                Collectors.mapping(Appointment::getAppointmentTime, Collectors.toList())));
    }

    private static List<LocalTime> slots(Branch branch, LocalDate date,
            List<LocalTime> reserved, List<LocalTime> patientTimes) {
        var now = LocalDateTime.now(ZONE);
        if (date.isBefore(now.toLocalDate())) return List.of();
        var result = new ArrayList<LocalTime>();
        for (int seconds = branch.getServiceOpen().toSecondOfDay();
                seconds + SLOT_MINUTES * 60 <= branch.getServiceClose().toSecondOfDay();
                seconds += SLOT_MINUTES * 60) {
            var time = LocalTime.ofSecondOfDay(seconds);
            if (!LocalDateTime.of(date, time).isAfter(now.plusMinutes(PAYMENT_MINUTES))) continue;
            if (reserved.stream().anyMatch(existing -> overlaps(existing, time))
                    || patientTimes.stream().anyMatch(existing -> overlaps(existing, time))) continue;
            result.add(time);
        }
        return result;
    }

    private static boolean overlaps(LocalTime first, LocalTime second) {
        return Math.abs(Duration.between(first, second).toMinutes()) < SLOT_MINUTES;
    }
}
