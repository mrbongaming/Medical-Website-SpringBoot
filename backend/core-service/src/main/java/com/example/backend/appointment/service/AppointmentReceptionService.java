package com.example.backend.appointment.service;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AppointmentReceptionService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final AppointmentRepository appointments;
    private final UserAccountRepository users;
    private final JdbcTemplate jdbc;

    public AppointmentReceptionService(AppointmentRepository appointments,
            UserAccountRepository users, JdbcTemplate jdbc) {
        this.appointments = appointments;
        this.users = users;
        this.jdbc = jdbc;
    }

    @Transactional
    public void receive(String appointmentId, Jwt jwt) {
        var account = users.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String expectedRole = switch (String.valueOf(jwt.getClaimAsString("role"))) {
            case "STAFF" -> "staff";
            case "BRANCH_ADMIN" -> "branchAdmin";
            case "SUPER_ADMIN" -> "superAdmin";
            default -> "";
        };
        if (!expectedRole.equals(account.getRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền tiếp nhận.");

        var appointment = appointments.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!"SUPER_ADMIN".equals(jwt.getClaimAsString("role"))
                && (account.getBranch() == null
                        || !account.getBranch().getId().equals(appointment.getBranch().getId())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền tiếp nhận tại cơ sở này.");
        if (!"confirmed".equals(appointment.getStatus())
                || !appointment.getAppointmentDate().equals(LocalDate.now(BUSINESS_ZONE)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Chỉ tiếp nhận lịch đã xác nhận trong ngày khám.");

        LocalDateTime receivedAt = LocalDateTime.now(BUSINESS_ZONE);
        Integer billCount = jdbc.queryForObject(
                "select count(*) from bills where appointment_id = ?", Integer.class, appointmentId);
        if (billCount != null && billCount > 0) {
            int updated = jdbc.update("""
                    update bills set received_at = ?, received_by = ?
                    where appointment_id = ? and received_at is null
                    """, receivedAt, account.getId(), appointmentId);
            if (updated == 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch này đã được tiếp nhận.");
        } else {
            jdbc.update("""
                    insert into bills (appointment_id, insurance_snapshot, estimate_snapshot,
                        received_at, received_by)
                    values (?, ?, ?, ?, ?)
                    """, appointmentId, "{\"status\":\"none\"}", "{}", receivedAt, account.getId());
        }
    }
}
