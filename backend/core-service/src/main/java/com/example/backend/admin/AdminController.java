package com.example.backend.admin;

import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final JdbcTemplate jdbc;
    private final UserAccountRepository accounts;
    private final AuditLogService audit;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AdminController(JdbcTemplate jdbc, UserAccountRepository accounts, AuditLogService audit) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.audit = audit;
    }

    @GetMapping("/users")
    public List<ManagedUser> users(@AuthenticationPrincipal Jwt jwt) {
        var admin = requireAdmin(jwt);
        String branchId = branchScope(admin, jwt);
        return jdbc.query("""
                select u.id, u.name, u.role, u.phone, u.branch_id, u.active, a.email
                from user_accounts u
                left join antam_auth.auth_users a on a.id = u.id
                where u.role in ('staff', 'branchAdmin')
                  and (? is null or (u.branch_id = ? and u.role = 'staff'))
                order by u.name, u.id
                """, (rs, index) -> new ManagedUser(
                rs.getString("id"), rs.getString("name"), rs.getString("role"),
                rs.getString("email"), rs.getString("phone"), rs.getString("branch_id"),
                rs.getBoolean("active")), branchId, branchId);
    }

    @GetMapping("/audit")
    public List<AuditLogService.AuditRow> audit(@AuthenticationPrincipal Jwt jwt) {
        var admin = requireAdmin(jwt);
        return audit.list(branchScope(admin, jwt));
    }

    @PostMapping("/users")
    @Transactional
    public ManagedUser create(@AuthenticationPrincipal Jwt jwt, @RequestBody UserInput input) {
        var admin = requireAdmin(jwt);
        String branchId = validateInput(input, admin, jwt, null);
        if (input.password() == null || input.password().length() < 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu cần ít nhất 8 ký tự.");
        String id = UUID.randomUUID().toString();
        String role = authRole(input.role());
        try {
            jdbc.update("""
                    insert into antam_auth.auth_users
                        (id, email, password_hash, full_name, provider, role, active,
                         email_verified, email_verified_at, created_at, updated_at)
                    values (?, ?, ?, ?, 'LOCAL', ?, ?, true, utc_timestamp(6),
                            utc_timestamp(6), utc_timestamp(6))
                    """, id, input.email().trim().toLowerCase(Locale.ROOT),
                    passwordEncoder.encode(input.password()), input.name().trim(), role,
                    input.active());
            jdbc.update("""
                    insert into user_accounts (id, name, role, phone, branch_id, active, version)
                    values (?, ?, ?, ?, ?, ?, 0)
                    """, id, input.name().trim(), input.role(), input.phone().trim(),
                    branchId, input.active());
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Email hoặc số điện thoại đã được sử dụng.", exception);
        }
        audit.record(jwt, "save", "system", "user", id, branchId, "Tạo tài khoản nhân sự");
        return new ManagedUser(id, input.name().trim(), input.role(), input.email().trim(),
                input.phone().trim(), branchId, input.active());
    }

    @PutMapping("/users/{id}")
    @Transactional
    public ManagedUser update(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
            @RequestBody UserInput input) {
        var admin = requireAdmin(jwt);
        var existing = findUser(id);
        String branchId = validateInput(input, admin, jwt, existing);
        if (input.password() != null && !input.password().isBlank() && input.password().length() < 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu cần ít nhất 8 ký tự.");
        try {
            jdbc.update("""
                    update user_accounts set name = ?, role = ?, phone = ?, active = ?, version = version + 1
                    where id = ?
                    """, input.name().trim(), input.role(), input.phone().trim(), input.active(), id);
            jdbc.update("""
                    update antam_auth.auth_users set email = ?, full_name = ?, role = ?, active = ?,
                        updated_at = utc_timestamp(6) where id = ?
                    """, input.email().trim().toLowerCase(Locale.ROOT), input.name().trim(),
                    authRole(input.role()), input.active(), id);
            if (input.password() != null && !input.password().isBlank())
                jdbc.update("update antam_auth.auth_users set password_hash = ? where id = ?",
                        passwordEncoder.encode(input.password()), id);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Email hoặc số điện thoại đã được sử dụng.", exception);
        }
        audit.record(jwt, "save", "system", "user", id, branchId, "Cập nhật tài khoản nhân sự");
        return new ManagedUser(id, input.name().trim(), input.role(), input.email().trim(),
                input.phone().trim(), branchId, input.active());
    }

    @DeleteMapping("/users/{id}")
    @Transactional
    public void deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        var admin = requireAdmin(jwt);
        var existing = findUser(id);
        requireTargetScope(admin, jwt, existing);
        jdbc.update("update user_accounts set active = false, version = version + 1 where id = ?", id);
        jdbc.update("update antam_auth.auth_users set active = false, updated_at = utc_timestamp(6) where id = ?", id);
        audit.record(jwt, "remove", "system", "user", id,
                existing.getBranch().getId(), "Ngừng hoạt động tài khoản nhân sự");
    }

    private UserAccount requireAdmin(Jwt jwt) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var account = accounts.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        boolean superAdmin = "SUPER_ADMIN".equals(jwt.getClaimAsString("role"))
                && "superAdmin".equals(account.getRole());
        boolean branchAdmin = "BRANCH_ADMIN".equals(jwt.getClaimAsString("role"))
                && "branchAdmin".equals(account.getRole()) && account.getBranch() != null;
        if (!superAdmin && !branchAdmin) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return account;
    }

    private static String branchScope(UserAccount admin, Jwt jwt) {
        return "SUPER_ADMIN".equals(jwt.getClaimAsString("role"))
                ? null : admin.getBranch().getId();
    }

    private UserAccount findUser(String id) {
        return accounts.findById(id)
                .filter(account -> List.of("staff", "branchAdmin").contains(account.getRole()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void requireTargetScope(UserAccount admin, Jwt jwt, UserAccount target) {
        String scope = branchScope(admin, jwt);
        if (target.getBranch() == null || (scope != null &&
                (!"staff".equals(target.getRole()) || !scope.equals(target.getBranch().getId()))))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private String validateInput(UserInput input, UserAccount admin, Jwt jwt, UserAccount existing) {
        if (input == null || input.name() == null || input.name().isBlank()
                || input.email() == null || !input.email().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || input.phone() == null || !input.phone().matches("0[0-9]{9}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên, email hoặc số điện thoại không hợp lệ.");
        if (input.role() == null || !List.of("staff", "branchAdmin").contains(input.role()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vai trò không hợp lệ.");
        String scope = branchScope(admin, jwt);
        if (scope != null && !"staff".equals(input.role()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String branchId = input.branchId();
        if (branchId == null || branchId.isBlank() ||
                jdbc.queryForObject("select count(*) from branches where id = ? and active = true",
                        Integer.class, branchId) == 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cơ sở không hợp lệ.");
        if (scope != null && !scope.equals(branchId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (existing != null) {
            requireTargetScope(admin, jwt, existing);
            if (!branchId.equals(existing.getBranch().getId()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Không thể chuyển tài khoản sang cơ sở khác.");
        }
        return branchId;
    }

    private static String authRole(String role) {
        return "branchAdmin".equals(role) ? "BRANCH_ADMIN" : "STAFF";
    }

    public record UserInput(String name, String email, String password, String phone,
            String branchId, String role, boolean active) {}
    public record ManagedUser(String id, String name, String role, String email, String phone,
            String branchId, boolean active) {}
}
