package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.schedule.DoctorAvailabilityService;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AppointmentReviewService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final long APPOINTMENT_INTERVAL_MINUTES = 30;

    private final AppointmentRepository appointments;
    private final UserAccountRepository userAccounts;
    private final DoctorAvailabilityService availability;

    public AppointmentReviewService(
            AppointmentRepository appointments,
            UserAccountRepository userAccounts,
            DoctorAvailabilityService availability) {
        this.appointments = appointments;
        this.userAccounts = userAccounts;
        this.availability = availability;
    }

    @Transactional(readOnly = true)
    public List<LocalTime> availableFacilityTimes(String appointmentId, Jwt jwt) {
        var reviewer = userAccounts.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String role = jwt.getClaimAsString("role");
        requireReviewerRole(reviewer, role);
        var appointment = appointments.findById(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        requireBranchAccess(reviewer, role, appointment);
        if (!"facility".equals(appointment.getBookingMode())
                || !"pending".equals(appointment.getStatus())
                || !("not_due".equals(appointment.getPaymentStatus())
                        || "paid".equals(appointment.getPaymentStatus()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return facilityTimes(appointment);
    }

    @Transactional
    public void review(String appointmentId, AppointmentReviewRequest request, Jwt jwt) {
        var reviewer = userAccounts.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Tài khoản không hợp lệ."));
        String role = jwt.getClaimAsString("role");
        requireReviewerRole(reviewer, role);

        var appointment = appointments.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn."));
        requireBranchAccess(reviewer, role, appointment);
        if (!"pending".equals(appointment.getStatus())
                || !("not_due".equals(appointment.getPaymentStatus())
                        || "paid".equals(appointment.getPaymentStatus()))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Chỉ có thể duyệt lịch đang chờ nhân viên xác nhận.");
        }

        String status = request.status().trim();
        OffsetDateTime reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        if ("confirmed".equals(status)) {
            var scheduledTime = appointment.getAppointmentTime() == null
                    ? LocalTime.MAX : appointment.getAppointmentTime();
            if (!LocalDateTime.of(appointment.getAppointmentDate(), scheduledTime)
                    .isAfter(LocalDateTime.now(BUSINESS_ZONE)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Đã quá giờ xác nhận lịch.");
            LocalTime time = "facility".equals(appointment.getBookingMode())
                    ? validateFacilityTime(appointment, request.time())
                    : null;
            if (appointment.getDoctor() != null && "not_due".equals(appointment.getPaymentStatus())) {
                boolean free = availability.preview().stream().anyMatch(day ->
                        day.doctorId().equals(appointment.getDoctor().getId())
                                && day.date().equals(appointment.getAppointmentDate())
                                && day.times().contains(appointment.getAppointmentTime()));
                if (!free) throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Khung giờ đã được xác nhận cho lịch khác. Vui lòng từ chối yêu cầu này.");
            }
            if ("paid".equals(appointment.getPaymentStatus())) {
                // Appointments paid under the previous flow remain reviewable.
                appointment.confirmAppointment(jwt.getSubject(), reviewedAt, time);
            } else {
                appointment.approveForPayment(jwt.getSubject(), reviewedAt, time,
                        reviewedAt.plusMinutes(20));
            }
            try {
                appointments.flush();
            } catch (DataIntegrityViolationException conflict) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Khung giờ vừa được giữ cho lịch khác.", conflict);
            }
        } else if ("rejected".equals(status)) {
            String reason = request.reason() == null ? "" : request.reason().trim();
            if (reason.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do từ chối.");
            }
            appointment.rejectAppointment(jwt.getSubject(), reviewedAt, reason);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái duyệt không hợp lệ.");
        }
    }

    @Transactional
    public void cancel(String appointmentId, String reason, Jwt jwt) {
        var account = userAccounts.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        var appointment = appointments.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String role = jwt.getClaimAsString("role");
        if ("PATIENT".equals(role)) {
            if (!"patient".equals(account.getRole()) ||
                    !appointment.getBookedBy().getId().equals(account.getId()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } else {
            requireReviewerRole(account, role);
            requireBranchAccess(account, role, appointment);
        }
        if (!java.util.Set.of("awaiting_payment", "pending", "confirmed").contains(appointment.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch này không thể hủy.");
        var appointmentTime = appointment.getAppointmentTime() == null
                ? LocalTime.MAX : appointment.getAppointmentTime();
        if (!LocalDateTime.of(appointment.getAppointmentDate(), appointmentTime)
                .isAfter(LocalDateTime.now(BUSINESS_ZONE)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đã quá giờ hủy lịch.");
        appointment.cancel(reason == null ? "" : reason.trim());
    }

    private LocalTime validateFacilityTime(Appointment appointment, LocalTime time) {
        if (time == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Cần nhập giờ tiếp nhận dự kiến.");
        }
        if (!facilityTimes(appointment).contains(time)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Khung giờ tiếp nhận không còn khả dụng. Vui lòng chọn giờ khác.");
        }
        return time;
    }

    private List<LocalTime> facilityTimes(Appointment appointment) {
        var branch = appointment.getBranch();
        LocalTime open = branch.getServiceOpen() == null
                ? LocalTime.of(7, 30)
                : branch.getServiceOpen();
        LocalTime close = branch.getServiceClose() == null
                ? LocalTime.of(17, 0)
                : branch.getServiceClose();
        var date = appointment.getAppointmentDate();
        var now = LocalDateTime.now(BUSINESS_ZONE);
        if (!close.isAfter(open) || date.isBefore(now.toLocalDate())) return List.of();

        var reserved = appointments.findReservedFacilityTimes(branch.getId(), date, appointment.getId());
        var patientAppointments = appointments.findLiveAppointmentTimes(
                appointment.getBookedBy().getId(), date, appointment.getId());
        var result = new ArrayList<LocalTime>();
        for (int seconds = open.toSecondOfDay();
                seconds + APPOINTMENT_INTERVAL_MINUTES * 60 <= close.toSecondOfDay();
                seconds += APPOINTMENT_INTERVAL_MINUTES * 60) {
            var time = LocalTime.ofSecondOfDay(seconds);
            // Staff must leave the complete payment window before today's visit.
            if (!LocalDateTime.of(date, time).isAfter(now.plusMinutes(20))) continue;
            LocalTime slot = time;
            if (reserved.stream().anyMatch(existing -> overlaps(existing, slot))
                    || patientAppointments.stream().anyMatch(existing -> overlaps(existing, slot))) continue;
            result.add(slot);
        }
        return result;
    }

    private static boolean overlaps(LocalTime first, LocalTime second) {
        return Math.abs(Duration.between(first, second).toMinutes()) < APPOINTMENT_INTERVAL_MINUTES;
    }

    private static void requireReviewerRole(UserAccount reviewer, String role) {
        String expectedRole = switch (role == null ? "" : role) {
            case "STAFF" -> "staff";
            case "BRANCH_ADMIN" -> "branchAdmin";
            case "SUPER_ADMIN" -> "superAdmin";
            default -> null;
        };
        if (expectedRole == null || !expectedRole.equals(reviewer.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền duyệt lịch hẹn.");
        }
    }

    private static void requireBranchAccess(
            UserAccount reviewer, String role, Appointment appointment) {
        if ("SUPER_ADMIN".equals(role)) return;
        if (reviewer.getBranch() == null
                || !reviewer.getBranch().getId().equals(appointment.getBranch().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Không có quyền duyệt lịch hẹn tại cơ sở này.");
        }
    }
}
