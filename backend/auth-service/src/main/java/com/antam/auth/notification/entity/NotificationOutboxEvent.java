package com.antam.auth.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notification_outbox")
public class NotificationOutboxEvent {
    public static final String PENDING = "PENDING";
    public static final String PUBLISHED = "PUBLISHED";

    @Id
    @Column(name = "event_id", length = 36)
    private String eventId;
    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private Map<String, String> payload;
    @Column(nullable = false, length = 16)
    private String status;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "last_error", length = 1000)
    private String lastError;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "published_at")
    private Instant publishedAt;

    protected NotificationOutboxEvent() {}

    public NotificationOutboxEvent(String eventId, String eventType, Map<String, String> payload) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = Map.copyOf(payload);
        this.status = PENDING;
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        status = PUBLISHED;
        publishedAt = Instant.now();
        lastError = null;
        payload = Map.of();
    }

    public void recordFailure(String message) {
        attempts++;
        lastError = message == null ? "Unknown RabbitMQ publishing error"
                : message.substring(0, Math.min(1000, message.length()));
    }

    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public Map<String, String> getPayload() { return payload; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
