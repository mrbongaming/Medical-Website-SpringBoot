package com.example.backend.payment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentExpirationSchedulerTests {
    @Mock private JdbcTemplate jdbc;

    @Test
    void expiresOverdueAttemptsAndReleasesExpiredAppointmentHolds() {
        var scheduler = new PaymentExpirationScheduler(jdbc);

        scheduler.expirePendingPayments();

        var statements = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(3)).update(statements.capture());
        assertThat(statements.getAllValues())
                .anySatisfy(sql -> assertThat(sql)
                        .contains("pa.status = 'pending'")
                        .contains("pa.expires_at <= utc_timestamp(6)"))
                .anySatisfy(sql -> assertThat(sql)
                        .contains("status = 'awaiting_payment'")
                        .contains("slot_hold_expires_at <= utc_timestamp(6)")
                        .contains("version = version + 1"))
                .anySatisfy(sql -> assertThat(sql)
                        .contains("status = 'pending'")
                        .contains("payment_status = 'not_due'")
                        .contains("appointment_time <= time("));
    }
}
