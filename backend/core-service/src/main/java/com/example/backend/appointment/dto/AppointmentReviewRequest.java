package com.example.backend.appointment.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalTime;

public record AppointmentReviewRequest(
        @NotBlank String status,
        String reason,
        LocalTime time,
        String doctorId) {}
