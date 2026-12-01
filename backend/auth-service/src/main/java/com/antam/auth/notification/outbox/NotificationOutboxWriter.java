package com.antam.auth.notification.outbox;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationOutboxWriter {
    private final NotificationOutboxRepository events;

    public NotificationOutboxWriter(NotificationOutboxRepository events) {
        this.events = events;
    }

    @Transactional
    public void enqueue(String eventType, Map<String, String> payload) {
        events.save(new NotificationOutboxEvent(UUID.randomUUID().toString(), eventType, payload));
    }
}
