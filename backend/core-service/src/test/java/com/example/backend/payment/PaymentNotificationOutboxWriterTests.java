package com.example.backend.payment;

import com.example.backend.notification.NotificationOutboxEvent;
import com.example.backend.notification.NotificationOutboxRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import com.example.backend.notification.NotificationOutboxWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentNotificationOutboxWriterTests {
    @Mock private JdbcTemplate jdbc;
    @Mock private NotificationOutboxRepository events;

    @Test
    void persistsAppointmentConfirmationWithJpaInTheCoreNotificationOutbox() {
        when(jdbc.queryForObject(
                "select email from antam_auth.auth_users where id = ?", String.class, "user-id"))
                .thenReturn("patient@example.com");
        var writer = new NotificationOutboxWriter(jdbc, events);

        writer.appointmentConfirmed("user-id", "Patient Name", "AT-123", "2030-01-02 lúc 09:30");

        var event = ArgumentCaptor.forClass(NotificationOutboxEvent.class);
        verify(events).save(event.capture());
        assertThat(UUID.fromString(event.getValue().getEventId())).isNotNull();
        assertThat(event.getValue().getEventType()).isEqualTo("APPOINTMENT_CONFIRMED");
        assertThat(event.getValue().getStatus()).isEqualTo(NotificationOutboxEvent.PENDING);
        assertThat(event.getValue().getPayload())
                .containsEntry("to", "patient@example.com")
                .containsEntry("name", "Patient Name")
                .containsEntry("appointmentCode", "AT-123")
                .containsEntry("schedule", "2030-01-02 lúc 09:30");
    }

    @Test
    void persistsPaymentSuccessWithJpaInTheCoreNotificationOutbox() {
        when(jdbc.queryForObject(
                "select email from antam_auth.auth_users where id = ?", String.class, "user-id"))
                .thenReturn("patient@example.com");
        var writer = new NotificationOutboxWriter(jdbc, events);

        writer.paymentSucceeded("user-id", "Patient Name", "AT-123", "2030-01-02 lúc 09:30");

        var event = ArgumentCaptor.forClass(NotificationOutboxEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo("PAYMENT_SUCCEEDED");
        assertThat(event.getValue().getPayload())
                .containsEntry("to", "patient@example.com")
                .containsEntry("name", "Patient Name")
                .containsEntry("appointmentCode", "AT-123")
                .containsEntry("schedule", "2030-01-02 lúc 09:30");
    }
}
