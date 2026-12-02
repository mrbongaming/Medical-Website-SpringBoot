package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentResponse;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AppointmentQueryService {
    private final AppointmentRepository repository;
    private final UserAccountRepository userAccounts;
    private final JdbcTemplate jdbc;

    public AppointmentQueryService(AppointmentRepository repository,
            UserAccountRepository userAccounts, JdbcTemplate jdbc) {
        this.repository = repository;
        this.userAccounts = userAccounts;
        this.jdbc = jdbc;
    }

    public List<AppointmentResponse> forUser(String userId, String role) {
        var account = userAccounts.findById(userId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hợp lệ."));
        if ("PATIENT".equals(role)) {
            requireRole(account, "patient");
            return responses(repository.findAllByBookedByIdOrderByAppointmentDateDescAppointmentTimeDesc(userId));
        }
        var appointments = switch (role) {
            case "STAFF" -> repository.findAllForBranch(requireBranch(account, "staff"));
            case "BRANCH_ADMIN" -> repository.findAllForBranch(requireBranch(account, "branchAdmin"));
            case "DOCTOR" -> repository.findAllForDoctor(requireDoctor(account));
            case "SUPER_ADMIN" -> {
                requireRole(account, "superAdmin");
                yield repository.findAllForAdministrators();
            }
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền xem lịch hẹn.");
        };
        return responses(appointments);
    }

    private static String requireBranch(UserAccount account, String expectedRole) {
        requireRole(account, expectedRole);
        if (account.getBranch() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản chưa được gán cơ sở.");
        }
        return account.getBranch().getId();
    }

    private static String requireDoctor(UserAccount account) {
        requireRole(account, "doctor");
        if (account.getDoctor() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản chưa được gán bác sĩ.");
        }
        return account.getDoctor().getId();
    }

    private static void requireRole(UserAccount account, String expectedRole) {
        if (!expectedRole.equals(account.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vai trò tài khoản không hợp lệ.");
        }
    }

    private List<AppointmentResponse> responses(List<Appointment> appointments) {
        if (appointments.isEmpty()) return List.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(appointments.size(), "?"));
        Map<String, LocalDateTime> received = jdbc.query("""
                select appointment_id, received_at from bills
                where received_at is not null and appointment_id in (%s)
                """.formatted(placeholders), rs -> {
            var result = new java.util.HashMap<String, LocalDateTime>();
            while (rs.next())
                result.put(rs.getString("appointment_id"), rs.getTimestamp("received_at").toLocalDateTime());
            return result;
        }, appointments.stream().map(Appointment::getId).toArray());
        return appointments.stream()
                .map(appointment -> AppointmentResponse.from(appointment, received.get(appointment.getId())))
                .toList();
    }
}
