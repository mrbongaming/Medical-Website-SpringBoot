package com.example.backend.user;

import com.example.backend.user.repository.UserAccountRepository;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private static final Pattern PHONE = Pattern.compile("0[0-9]{9}");
    private final UserAccountRepository users;

    public ProfileController(UserAccountRepository users) {
        this.users = users;
    }

    @GetMapping
    @Transactional
    public Profile get(@AuthenticationPrincipal Jwt jwt) {
        ensureAccount(jwt);
        var account = users.findById(jwt.getSubject()).orElseThrow();
        return new Profile(
                account.getName(),
                account.getPhone(),
                account.getBirthDate(),
                account.getAddress(),
                account.getBranch() == null ? null : account.getBranch().getId(),
                account.getDoctor() == null ? null : account.getDoctor().getId());
    }

    @PutMapping
    @Transactional
    public Profile update(@AuthenticationPrincipal Jwt jwt, @RequestBody Profile input) {
        ensureAccount(jwt);
        if (input.phone() != null && !input.phone().isBlank() && !PHONE.matcher(input.phone()).matches())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số điện thoại không hợp lệ.");
        if (input.birthDate() != null && input.birthDate().isAfter(LocalDate.now()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày sinh không hợp lệ.");
        var phone = input.phone() == null || input.phone().isBlank() ? null : input.phone();
        try {
            var account = users.findById(jwt.getSubject()).orElseThrow();
            account.updateProfile(phone, input.birthDate(), input.address());
            users.saveAndFlush(account);
        } catch (DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại đã được sử dụng.");
        }
        return get(jwt);
    }

    @Transactional
    public void ensureAccount(Jwt jwt) {
        String role = switch (jwt.getClaimAsString("role")) {
            case "DOCTOR" -> "doctor";
            case "STAFF" -> "staff";
            case "BRANCH_ADMIN" -> "branchAdmin";
            case "SUPER_ADMIN" -> "superAdmin";
            default -> "patient";
        };
        users.insertIfAbsent(jwt.getSubject(), jwt.getClaimAsString("name"), role);
    }

    public record Profile(
            String name, String phone, LocalDate birthDate, String address, String branchId, String doctorId) {}
}
