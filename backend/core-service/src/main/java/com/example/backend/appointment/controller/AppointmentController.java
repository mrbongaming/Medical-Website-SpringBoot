package com.example.backend.appointment.controller;

import com.example.backend.appointment.dto.AppointmentResponse;
import com.example.backend.appointment.dto.AppointmentReviewRequest;
import com.example.backend.appointment.dto.CreateAppointmentRequest;
import com.example.backend.appointment.service.AppointmentBookingService;
import com.example.backend.appointment.service.AppointmentQueryService;
import com.example.backend.appointment.service.AppointmentReceptionService;
import com.example.backend.appointment.service.AppointmentReviewService;
import com.example.backend.appointment.service.FacilityAvailabilityService;
import com.example.backend.user.repository.UserAccountRepository;
import jakarta.validation.Valid;
import java.time.LocalTime;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentQueryService service;
    private final AppointmentBookingService booking;
    private final AppointmentReviewService reviews;
    private final AppointmentReceptionService reception;
    private final FacilityAvailabilityService facilities;
    private final UserAccountRepository users;

    public AppointmentController(
            AppointmentQueryService service,
            AppointmentBookingService booking,
            AppointmentReviewService reviews, AppointmentReceptionService reception,
            FacilityAvailabilityService facilities,
            UserAccountRepository users) {
        this.service = service;
        this.booking = booking;
        this.reviews = reviews;
        this.reception = reception;
        this.facilities = facilities;
        this.users = users;
    }

    @GetMapping("/patients/lookup")
    public PatientLookup patientByPhone(@RequestParam String phone, @AuthenticationPrincipal Jwt jwt) {
        var staff = users.findById(jwt.getSubject())
                .filter(user -> user.isActive() && "STAFF".equals(jwt.getClaimAsString("role"))
                        && "staff".equals(user.getRole()) && user.getBranch() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (!phone.matches("0[0-9]{9}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var patient = users.findByPhoneAndRoleAndActiveTrue(phone, "patient")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chưa có tài khoản bệnh nhân với số điện thoại này."));
        return new PatientLookup(patient.getId(), patient.getName(), patient.getPhone(), staff.getBranch().getId());
    }

    public record PatientLookup(String id, String name, String phone, String branchId) {}

    @GetMapping
    public List<AppointmentResponse> currentUserAppointments(
            @AuthenticationPrincipal Jwt jwt) {
        return service.forUser(jwt.getSubject(), jwt.getClaimAsString("role"));
    }

    @GetMapping("/available-dates")
    public List<LocalDate> availableFacilityDates(@RequestParam String branchId,
            @RequestParam(required = false) String patientId, @AuthenticationPrincipal Jwt jwt) {
        String role = jwt.getClaimAsString("role");
        String bookingPatientId;
        if ("PATIENT".equals(role)) {
            if (patientId != null && !patientId.isBlank() && !patientId.equals(jwt.getSubject()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            bookingPatientId = jwt.getSubject();
        } else if ("STAFF".equals(role)) {
            users.findById(jwt.getSubject())
                    .filter(user -> user.isActive() && "staff".equals(user.getRole())
                            && user.getBranch() != null && user.getBranch().getId().equals(branchId))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
            bookingPatientId = users.findById(patientId == null ? "" : patientId)
                    .filter(user -> user.isActive() && "patient".equals(user.getRole()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Hãy tìm tài khoản khách trước khi chọn ngày khám.")).getId();
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return facilities.availableDates(branchId, bookingPatientId);
    }

    @PostMapping
    public java.util.Map<String, String> create(@Valid @RequestBody CreateAppointmentRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return java.util.Map.of("id", booking.book(request, jwt));
    }

    @GetMapping("/{appointmentId}/available-times")
    public List<LocalTime> availableFacilityTimes(
            @PathVariable String appointmentId, @AuthenticationPrincipal Jwt jwt) {
        return reviews.availableFacilityTimes(appointmentId, jwt);
    }

    @PatchMapping("/{appointmentId}/review")
    public ResponseEntity<Void> review(
            @PathVariable String appointmentId,
            @Valid @RequestBody AppointmentReviewRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        reviews.review(appointmentId, request, jwt);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{appointmentId}/receive")
    public ResponseEntity<Void> receive(@PathVariable String appointmentId,
            @AuthenticationPrincipal Jwt jwt) {
        reception.receive(appointmentId, jwt);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{appointmentId}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable String appointmentId,
            @RequestBody CancelRequest request, @AuthenticationPrincipal Jwt jwt) {
        reviews.cancel(appointmentId, request.reason(), jwt);
        return ResponseEntity.noContent().build();
    }

    public record CancelRequest(String reason) {}
}
