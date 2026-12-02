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

    @Scheduled(fixedDelayString = "${app.payment.expiration-scan-interval-ms:10000}")
    @Transactional
    public void expirePendingPayments() {
        jdbc.update("""
                update payment_attempts pa
                join appointments a on a.id = pa.appointment_id
                set pa.status = 'expired',
                    pa.updated_at = utc_timestamp(6)
                where pa.status = 'pending'
                  and (
                    pa.expires_at is null
                    or pa.expires_at <= utc_timestamp(6)
                    or a.status <> 'awaiting_payment'
                    or a.payment_status <> 'pending'
                    or a.slot_hold_expires_at is null
                    or a.slot_hold_expires_at <= utc_timestamp(6)
                  )
                """);
        jdbc.update("""
                update appointments
                set status = 'cancelled',
                    payment_status = 'expired',
                    reason = 'Quá 20 phút chưa thanh toán.',
                    version = version + 1
                where status = 'awaiting_payment'
                  and payment_status = 'pending'
                  and (
                    slot_hold_expires_at is null
                    or slot_hold_expires_at <= utc_timestamp(6)
                  )
                """);
        jdbc.update("""
                update appointments
                set status = 'cancelled',
                    reason = 'Quá giờ khám trước khi được duyệt.',
                    version = version + 1
                where status = 'pending'
                  and payment_status = 'not_due'
                  and (appointment_date < date(date_add(utc_timestamp(6), interval 7 hour))
                       or (appointment_date = date(date_add(utc_timestamp(6), interval 7 hour))
                           and appointment_time is not null
                           and appointment_time <= time(date_add(utc_timestamp(6), interval 7 hour))))
                """);
    }
}
