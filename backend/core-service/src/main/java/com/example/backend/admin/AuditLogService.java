package com.example.backend.admin;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {
    private final JdbcTemplate jdbc;

    public AuditLogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(Jwt actor, String action, String module, String subjectType,
            String subjectId, String branchId, String reason) {
        String actorName = jdbc.query("select name from user_accounts where id = ?",
                rs -> rs.next() ? rs.getString(1) : actor.getSubject(), actor.getSubject());
        jdbc.update("""
                insert into audit_logs
                    (id, actor_id, actor_name, actor_role, action, module, subject_type,
                     subject_id, branch_id, reason, result, severity, details, occurred_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'success', 'info', '{}', utc_timestamp(6))
                """, UUID.randomUUID().toString(), actor.getSubject(),
                actorName, actor.getClaimAsString("role"), action, module,
                subjectType, subjectId, branchId, reason);
    }

    public List<AuditRow> list(String branchId) {
        return jdbc.query("""
                select id, actor_id, actor_name, actor_role, action, module, subject_type,
                       subject_id, branch_id, reason, result, severity, occurred_at
                from audit_logs
                where (? is null or branch_id = ?)
                order by occurred_at desc, id desc
                limit 500
                """, (rs, index) -> new AuditRow(
                rs.getString("id"), rs.getString("actor_id"), rs.getString("actor_name"),
                rs.getString("actor_role"), rs.getString("action"), rs.getString("module"),
                rs.getString("subject_type"), rs.getString("subject_id"),
                rs.getString("branch_id"), rs.getString("reason"), rs.getString("result"),
                rs.getString("severity"), rs.getObject("occurred_at", LocalDateTime.class)
                        .atOffset(ZoneOffset.UTC).toString()), branchId, branchId);
    }

    public record AuditRow(String id, String actorId, String actorName, String actorRole,
            String action, String module, String subjectType, String subjectId,
            String branchId, String reason, String result, String severity, String at) {}
}
