package com.example.backend.notification;

import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxEvent, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from NotificationOutboxEvent event "
            + "where event.status = :status order by event.createdAt, event.eventId")
    List<NotificationOutboxEvent> findByStatusForUpdate(
            @Param("status") String status, Pageable pageable);
}
