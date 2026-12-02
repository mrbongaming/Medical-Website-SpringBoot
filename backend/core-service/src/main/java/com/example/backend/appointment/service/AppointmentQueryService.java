package com.example.backend.appointment.service;

import com.example.backend.appointment.dto.AppointmentResponse;
import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AppointmentQueryService {
    private final AppointmentRepository repository;
    private final UserAccountRepository userAccounts;

    public AppointmentQueryService(AppointmentRepository repository, UserAccountRepository userAccounts) {
        this.repository = repository;
        this.userAccounts = userAccounts;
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

    private static List<AppointmentResponse> responses(List<Appointment> appointments) {
        return appointments.stream().map(AppointmentResponse::from).toList();
    }
}
