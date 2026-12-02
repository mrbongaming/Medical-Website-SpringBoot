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
        verify(jdbc, times(2)).update(statements.capture());
        assertThat(statements.getAllValues())
                .anySatisfy(sql -> assertThat(sql)
                        .contains("pa.status = 'pending'")
                        .contains("date_add(pa.expires_at, interval 5 minute) <= current_timestamp(6)"))
                .anySatisfy(sql -> assertThat(sql)
                        .contains("status = 'awaiting_payment'")
                        .contains("date_add(slot_hold_expires_at, interval 5 minute) <= current_timestamp(6)")
                        .contains("version = version + 1"));
    }
}
