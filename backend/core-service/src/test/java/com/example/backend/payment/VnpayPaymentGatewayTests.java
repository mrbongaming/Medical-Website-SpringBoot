package com.example.backend.payment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VnpayPaymentGatewayTests {
    @Test
    void usesTheBackendAttemptExpiryInVnpayRequest() {
        var gateway = new VnpayPaymentGateway(
                "merchant",
                "secret",
                "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "https://example.test/payment-result");
        var expiresAt = OffsetDateTime.of(2030, 1, 2, 3, 4, 5, 0, ZoneOffset.ofHours(7));

        var result = gateway.createPayment(
                "attempt", "appointment", new BigDecimal("1200000"), "127.0.0.1", expiresAt);

        assertThat(result.status()).isEqualTo("ready");
        assertThat(result.paymentUrl()).contains("vnp_ExpireDate=20300102030405");
    }
}
