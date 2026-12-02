package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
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

    public AppointmentReviewService(
            AppointmentRepository appointments,
            UserAccountRepository userAccounts) {
        this.appointments = appointments;
        this.userAccounts = userAccounts;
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
                || !"paid".equals(appointment.getPaymentStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Chỉ có thể duyệt lịch đang chờ đã thanh toán.");
        }

        String status = request.status().trim();
        OffsetDateTime reviewedAt = OffsetDateTime.now(ZoneOffset.UTC);
        if ("confirmed".equals(status)) {
            LocalTime time = "facility".equals(appointment.getBookingMode())
                    ? validateFacilityTime(appointment, request.time())
                    : null;
            appointment.confirmAppointment(jwt.getSubject(), reviewedAt, time);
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

    private LocalTime validateFacilityTime(Appointment appointment, LocalTime time) {
        if (time == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Cần nhập giờ tiếp nhận dự kiến.");
        }
        var branch = appointment.getBranch();
        LocalTime open = branch.getServiceOpen() == null
                ? LocalTime.of(7, 30)
                : branch.getServiceOpen();
        LocalTime close = branch.getServiceClose() == null
                ? LocalTime.of(17, 0)
                : branch.getServiceClose();
        if (time.isBefore(open) || time.isAfter(close)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Giờ tiếp nhận phải nằm trong giờ hoạt động của cơ sở.");
        }
        if (!LocalDateTime.of(appointment.getAppointmentDate(), time)
                .isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Giờ tiếp nhận phải ở tương lai.");
        }

        String patientId = appointment.getBookedBy().getId();
        boolean overlaps = appointments.findLiveAppointmentTimes(
                        patientId, appointment.getAppointmentDate(), appointment.getId())
                .stream()
                .anyMatch(existing -> Math.abs(Duration.between(existing, time).toMinutes())
                        < APPOINTMENT_INTERVAL_MINUTES);
        if (overlaps) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Bệnh nhân đã có lịch trùng thời gian này.");
        }
        return time;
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
