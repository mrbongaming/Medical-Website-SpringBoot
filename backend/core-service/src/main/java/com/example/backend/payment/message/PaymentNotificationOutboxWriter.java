package com.example.backend.payment.message;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PaymentNotificationOutboxWriter {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public PaymentNotificationOutboxWriter(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void appointmentConfirmed(
            String userId, String patientName, String appointmentCode, String schedule) {
        var email = jdbc.queryForObject(
                "select email from antam_auth.auth_users where id = ?", String.class, userId);
        var payload = Map.of(
                "to", email,
                "name", patientName,
                "appointmentCode", appointmentCode,
                "schedule", schedule);
        try {
            var json = objectMapper.writeValueAsString(payload);
            jdbc.update("""
                    insert into antam_auth.notification_outbox
                        (event_id, event_type, payload, status, attempts)
                    values (?, 'APPOINTMENT_CONFIRMED', ?, 'PENDING', 0)
                    """, UUID.randomUUID().toString(), json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize appointment notification", exception);
        }
    }
}
