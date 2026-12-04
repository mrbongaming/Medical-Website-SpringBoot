package com.example.backend.notification;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationOutboxWriter {
    private final JdbcTemplate jdbc;
    private final NotificationOutboxRepository events;

    public NotificationOutboxWriter(JdbcTemplate jdbc, NotificationOutboxRepository events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @Transactional
    public void appointmentConfirmed(
            String userId, String patientName, String appointmentCode, String schedule) {
        writeNotification(
                "APPOINTMENT_CONFIRMED", userId, patientName, appointmentCode, schedule);
    }

    @Transactional
    public void paymentSucceeded(
            String userId, String patientName, String appointmentCode, String schedule) {
        writeNotification(
                "PAYMENT_SUCCEEDED", userId, patientName, appointmentCode, schedule);
    }

    private void writeNotification(
            String eventType, String userId, String patientName, String appointmentCode, String schedule) {
        var email = jdbc.queryForObject(
                "select email from antam_auth.auth_users where id = ?", String.class, userId);
        var payload = Map.of(
                "to", email,
                "name", patientName,
                "appointmentCode", appointmentCode,
                "schedule", schedule);
        events.save(new NotificationOutboxEvent(UUID.randomUUID().toString(), eventType, payload));
    }
}
