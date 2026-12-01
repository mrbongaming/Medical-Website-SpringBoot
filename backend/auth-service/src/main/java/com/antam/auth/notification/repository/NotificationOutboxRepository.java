package com.antam.auth.notification.repository;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.antam.auth.notification.entity.NotificationOutboxEvent;

import jakarta.persistence.LockModeType;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxEvent, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from NotificationOutboxEvent event "
            + "where event.status = :status order by event.createdAt")
    List<NotificationOutboxEvent> findByStatusForUpdate(@Param("status") String status, Pageable pageable);
}
