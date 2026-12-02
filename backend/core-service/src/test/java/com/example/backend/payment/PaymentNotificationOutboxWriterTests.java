package com.example.backend.payment;

import com.example.backend.payment.message.PaymentNotificationOutboxWriter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentNotificationOutboxWriterTests {
    @Mock private JdbcTemplate jdbc;

    @Test
    void persistsAppointmentConfirmationInTheSharedNotificationOutbox() {
        when(jdbc.queryForObject(
                "select email from antam_auth.auth_users where id = ?", String.class, "user-id"))
                .thenReturn("patient@example.com");
        var writer = new PaymentNotificationOutboxWriter(jdbc, new ObjectMapper());

        writer.appointmentConfirmed("user-id", "Patient Name", "AT-123", "2030-01-02 lúc 09:30");

        var sql = ArgumentCaptor.forClass(String.class);
        var arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), arguments.capture());
        assertThat(sql.getValue()).contains("antam_auth.notification_outbox")
                .contains("'APPOINTMENT_CONFIRMED'")
                .contains("'PENDING'");
        assertThat(UUID.fromString((String) arguments.getValue()[0])).isNotNull();
        assertThat((String) arguments.getValue()[1])
                .contains("\"to\":\"patient@example.com\"")
                .contains("\"name\":\"Patient Name\"")
                .contains("\"appointmentCode\":\"AT-123\"")
                .contains("\"schedule\":\"2030-01-02 lúc 09:30\"");
    }
}
