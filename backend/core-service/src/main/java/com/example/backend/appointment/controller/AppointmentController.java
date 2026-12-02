package com.example.backend.appointment.controller;

import com.example.backend.appointment.dto.AppointmentResponse;
import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.dto.CreateAppointmentRequest;
import com.example.backend.appointment.service.AppointmentBookingService;
import com.example.backend.appointment.service.AppointmentQueryService;
import com.example.backend.appointment.service.AppointmentReviewService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentQueryService service;
    private final AppointmentBookingService booking;
    private final AppointmentReviewService reviews;

    public AppointmentController(
            AppointmentQueryService service,
            AppointmentBookingService booking,
            AppointmentReviewService reviews) {
        this.service = service;
        this.booking = booking;
        this.reviews = reviews;
    }

    @GetMapping
    public List<AppointmentResponse> currentUserAppointments(
            @AuthenticationPrincipal Jwt jwt) {
        return service.forUser(jwt.getSubject(), jwt.getClaimAsString("role"));
    }

    @PostMapping
    public java.util.Map<String, String> create(@Valid @RequestBody CreateAppointmentRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return java.util.Map.of("id", booking.book(request, jwt));
    }

    @PatchMapping("/{appointmentId}/review")
    public ResponseEntity<Void> review(
            @PathVariable String appointmentId,
            @Valid @RequestBody AppointmentReviewRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        reviews.review(appointmentId, request, jwt);
        return ResponseEntity.noContent().build();
    }
}
