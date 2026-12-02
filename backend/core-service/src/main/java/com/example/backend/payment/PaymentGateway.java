package com.example.backend.payment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public interface PaymentGateway {
    PaymentStartResult createPayment(
            String attemptId, String appointmentId, BigDecimal amount, String clientIp, OffsetDateTime expiresAt);
}
