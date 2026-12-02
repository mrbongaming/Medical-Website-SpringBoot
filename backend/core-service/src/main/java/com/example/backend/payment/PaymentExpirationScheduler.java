package com.example.backend.payment;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentExpirationScheduler {
    private final JdbcTemplate jdbc;

    public PaymentExpirationScheduler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "${app.payment.expiration-scan-interval-ms:60000}")
    @Transactional
    public void expirePendingPayments() {
        jdbc.update("""
                update payment_attempts pa
                join appointments a on a.id = pa.appointment_id
                set pa.status = 'expired',
                    pa.updated_at = current_timestamp(6)
                where pa.status = 'pending'
                  and (
                    pa.expires_at is null
                    or date_add(pa.expires_at, interval %d minute) <= current_timestamp(6)
                    or a.status <> 'awaiting_payment'
                    or a.payment_status <> 'pending'
                    or a.slot_hold_expires_at is null
                    or date_add(a.slot_hold_expires_at, interval %d minute) <= current_timestamp(6)
                  )
                """.formatted(
                PaymentAttempt.CALLBACK_GRACE_MINUTES, PaymentAttempt.CALLBACK_GRACE_MINUTES));
        jdbc.update("""
                update appointments
                set status = 'cancelled',
                    payment_status = 'expired',
                    version = version + 1
                where status = 'awaiting_payment'
                  and payment_status = 'pending'
                  and (
                    slot_hold_expires_at is null
                    or date_add(slot_hold_expires_at, interval %d minute) <= current_timestamp(6)
                  )
                """.formatted(PaymentAttempt.CALLBACK_GRACE_MINUTES));
    }
}
