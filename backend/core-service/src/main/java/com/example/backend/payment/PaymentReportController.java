package com.example.backend.payment;

import com.example.backend.user.entity.UserAccount;
import com.example.backend.user.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reports")
public class PaymentReportController {
    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;

    public PaymentReportController(JdbcTemplate jdbc, UserAccountRepository users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    @GetMapping("/payments")
    public List<PaymentRow> payments(@AuthenticationPrincipal Jwt jwt) {
        UserAccount account = users.findById(jwt.getSubject())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        String role = jwt.getClaimAsString("role");
        String branchId;
        if ("SUPER_ADMIN".equals(role) && "superAdmin".equals(account.getRole())) {
            branchId = null;
        } else if ("BRANCH_ADMIN".equals(role) && "branchAdmin".equals(account.getRole())
                && account.getBranch() != null) {
            branchId = account.getBranch().getId();
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        String sql = """
                select id, appointment_id, branch_id, amount, payment_date, method
                from (
                    select concat('vnpay-', pa.id) as id, pa.appointment_id,
                           a.branch_id, pa.amount, date(pa.updated_at) as payment_date,
                           'vnpay' as method
                    from payment_attempts pa join appointments a on a.id = pa.appointment_id
                    where pa.status = 'paid' and not exists (
                        select 1 from payments existing
                        where existing.appointment_id = pa.appointment_id
                          and existing.reference = pa.id
                    )
                    union all
                    select p.id, p.appointment_id, p.branch_id, p.amount,
                           p.payment_date, p.method from payments p
                ) receipts
                where (? is null or branch_id = ?)
                order by payment_date desc, id desc
                """;
        return jdbc.query(sql, (rs, index) -> new PaymentRow(
                rs.getString("id"), rs.getString("appointment_id"), rs.getString("branch_id"),
                rs.getBigDecimal("amount"), rs.getDate("payment_date").toLocalDate().toString(),
                rs.getString("method")), branchId, branchId);
    }

    public record PaymentRow(String id, String appointmentId, String branchId,
            BigDecimal amount, String date, String method) {}
}
