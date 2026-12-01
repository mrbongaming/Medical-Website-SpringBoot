package com.antam.auth.notification.message;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.antam.auth.notification.NotificationRabbitConfiguration;
import com.antam.auth.notification.entity.NotificationOutboxEvent;
import com.antam.auth.notification.repository.NotificationOutboxRepository;

@Service
@ConditionalOnExpression("'${RABBITMQ_URL:}'.trim().length() > 0")
public class NotificationOutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxRelay.class);
    private static final int BATCH_SIZE = 25;
    private static final long CONFIRM_TIMEOUT_SECONDS = 10;

    private final NotificationOutboxRepository events;
    private final RabbitTemplate rabbit;
    private final ObjectMapper objectMapper;

    public NotificationOutboxRelay(
            NotificationOutboxRepository events, RabbitTemplate rabbit, ObjectMapper objectMapper) {
        this.events = events;
        this.rabbit = rabbit;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${app.notification-outbox.poll-interval:5000}")
    @Transactional
    public void relayPending() {
        var pending = events.findByStatusForUpdate(
                NotificationOutboxEvent.PENDING, PageRequest.of(0, BATCH_SIZE));
        for (var event : pending) {
            try {
                publish(event);
                event.markPublished();
            } catch (NotificationPublishException exception) {
                event.recordFailure(exception.getMessage());
                log.warn("RabbitMQ publish failed for notification event {}: {}",
                        event.getEventId(), exception.getMessage());
                if (Thread.currentThread().isInterrupted()) break;
            }
        }
    }

    private void publish(NotificationOutboxEvent event) {
        var envelope = new NotificationEventMessage(event.getEventId(), event.getEventType(), event.getPayload());
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setMessageId(event.getEventId());
        var correlation = new CorrelationData(event.getEventId());
        try {
            var message = new Message(objectMapper.writeValueAsBytes(envelope), properties);
            rabbit.send(
                    NotificationRabbitConfiguration.EXCHANGE,
                    NotificationRabbitConfiguration.ROUTING_KEY,
                    message,
                    correlation);
            var confirm = correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!confirm.ack()) {
                throw new NotificationPublishException("Broker negatively acknowledged the event");
            }
            if (correlation.getReturned() != null) {
                throw new NotificationPublishException("No RabbitMQ queue was bound to the notification event");
            }
        } catch (JacksonException | AmqpException | ExecutionException | TimeoutException exception) {
            throw new NotificationPublishException("Could not publish event to RabbitMQ", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new NotificationPublishException("Interrupted while waiting for RabbitMQ confirmation", exception);
        }
    }

    private record NotificationEventMessage(
            String eventId, String eventType, Map<String, String> payload) {}

    private static final class NotificationPublishException extends RuntimeException {
        NotificationPublishException(String message) { super(message); }
        NotificationPublishException(String message, Throwable cause) { super(message, cause); }
    }
}
