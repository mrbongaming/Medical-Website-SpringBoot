package com.antam.notification;

import com.antam.notification.email.NotificationEmailSender;
import com.antam.notification.email.message.NotificationEventListener;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NotificationEventListenerTests {
    @Test
    void routesAppointmentConfirmationEventToEmailSender() {
        var emails = mock(NotificationEmailSender.class);
        var listener = new NotificationEventListener(new ObjectMapper(), emails);
        var json = """
                {"eventId":"event-1","eventType":"APPOINTMENT_CONFIRMED","payload":{
                  "to":"patient@example.com","name":"Patient Name",
                  "appointmentCode":"AT-123","schedule":"2030-01-02 lúc 09:30"
                }}
                """;

        listener.receive(new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties()));

        verify(emails).appointmentConfirmed(
                "patient@example.com", "Patient Name", "AT-123", "2030-01-02 lúc 09:30");
    }

    @Test
    void routesPaymentSuccessEventToEmailSender() {
        var emails = mock(NotificationEmailSender.class);
        var listener = new NotificationEventListener(new ObjectMapper(), emails);
        var json = """
                {"eventId":"event-2","eventType":"PAYMENT_SUCCEEDED","payload":{
                  "to":"patient@example.com","name":"Patient Name",
                  "appointmentCode":"AT-123","schedule":"2030-01-02 lúc 09:30"
                }}
                """;

        listener.receive(new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties()));

        verify(emails).paymentSucceeded(
                "patient@example.com", "Patient Name", "AT-123", "2030-01-02 lúc 09:30");
    }
}
