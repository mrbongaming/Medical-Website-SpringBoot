package com.antam.notification.email.message;

import com.antam.notification.email.NotificationEmailSender;
import com.antam.notification.email.NotificationRabbitConfiguration;

import java.util.Map;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnExpression("'${RABBITMQ_URL:}'.trim().length() > 0")
public class NotificationEventListener {
    private final ObjectMapper objectMapper;
    private final NotificationEmailSender emails;

    public NotificationEventListener(ObjectMapper objectMapper, NotificationEmailSender emails) {
        this.objectMapper = objectMapper;
        this.emails = emails;
    }

    @RabbitListener(queues = NotificationRabbitConfiguration.QUEUE)
    public void receive(Message message) {
        NotificationEvent event;
        try {
            event = objectMapper.readValue(message.getBody(), NotificationEvent.class);
        } catch (JacksonException exception) {
            throw new AmqpRejectAndDontRequeueException("Invalid notification event JSON", exception);
        }
        if (event.eventId() == null || event.eventId().isBlank()
                || event.eventType() == null || event.payload() == null) {
            throw new AmqpRejectAndDontRequeueException("Incomplete notification event");
        }
        try {
            switch (event.eventType()) {
                case "EMAIL_VERIFICATION" -> emails.emailVerification(
                        required(event.payload(), "to"),
                        required(event.payload(), "name"),
                        required(event.payload(), "code"));
                case "WELCOME" -> emails.welcome(
                        required(event.payload(), "to"),
                        required(event.payload(), "name"));
                case "PASSWORD_RESET" -> emails.passwordReset(
                        required(event.payload(), "to"),
                        required(event.payload(), "name"),
                        required(event.payload(), "url"));
                case "APPOINTMENT_CONFIRMED" -> emails.appointmentConfirmed(
                        required(event.payload(), "to"),
                        required(event.payload(), "name"),
                        required(event.payload(), "appointmentCode"),
                        required(event.payload(), "schedule"));
                case "PAYMENT_SUCCEEDED" -> emails.paymentSucceeded(
                        required(event.payload(), "to"),
                        required(event.payload(), "name"),
                        required(event.payload(), "appointmentCode"),
                        required(event.payload(), "schedule"));
                default -> throw new AmqpRejectAndDontRequeueException(
                        "Unsupported notification event type: " + event.eventType());
            }
        } catch (IllegalArgumentException exception) {
            throw new AmqpRejectAndDontRequeueException("Invalid notification event payload", exception);
        }
    }

    private static String required(Map<String, String> payload, String key) {
        var value = payload.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Notification event is missing " + key);
        }
        return value;
    }

    private record NotificationEvent(String eventId, String eventType, Map<String, String> payload) {}
}
