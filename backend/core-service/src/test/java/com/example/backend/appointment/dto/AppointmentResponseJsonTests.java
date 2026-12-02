package com.example.backend.appointment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.boot.test.json.JacksonTester;

import static org.assertj.core.api.Assertions.assertThat;

@JsonTest
class AppointmentResponseJsonTests {
    @Autowired private JacksonTester<AppointmentResponse> json;

    @Test
    void serializesDateTimePriceAndStatusForFrontend() throws Exception {
        var response = new AppointmentResponse("AT-123", "patient-1", "Patient", "0920000000",
                "branch-1", null, "department-1", "specialty-1", null, "facility",
                LocalDate.of(2030, 1, 2), LocalTime.of(9, 30), "confirmed", "Khám tổng quát",
                new BigDecimal("120000.00"), "paid", BigDecimal.ZERO, null, null,
                LocalDateTime.of(2030, 1, 1, 10, 15));

        var serialized = json.write(response);

        assertThat(serialized).extractingJsonPathStringValue("@.id").isEqualTo("AT-123");
        assertThat(serialized).extractingJsonPathStringValue("@.date").isEqualTo("2030-01-02");
        assertThat(serialized).extractingJsonPathStringValue("@.time").isEqualTo("09:30:00");
        assertThat(serialized).extractingJsonPathStringValue("@.paymentStatus").isEqualTo("paid");
        assertThat(serialized).extractingJsonPathNumberValue("@.quotedPrice")
                .satisfies(value -> assertThat(value.intValue()).isEqualTo(120000));
    }
}
