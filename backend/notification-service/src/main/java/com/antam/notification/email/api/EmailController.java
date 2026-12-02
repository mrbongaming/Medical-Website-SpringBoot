package com.antam.notification.email.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.antam.notification.email.NotificationEmailSender;

@RestController
@RequestMapping("/internal/emails")
public class EmailController {
    private final NotificationEmailSender notifications;

    public EmailController(NotificationEmailSender notifications) {
        this.notifications = notifications;
    }

    @PostMapping("/welcome")
    public DeliveryResponse welcome(@Valid @RequestBody WelcomeRequest request) {
        var delivery = notifications.welcome(request.to(), request.name());
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/appointment-confirmed")
    public DeliveryResponse appointment(@Valid @RequestBody AppointmentRequest request) {
        var delivery = notifications.appointmentConfirmed(
                request.to(), request.name(), request.appointmentCode(), request.schedule());
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/verify-email")
    public DeliveryResponse verifyEmail(@Valid @RequestBody VerificationCodeRequest request) {
        var delivery = notifications.emailVerification(request.to(), request.name(), request.code());
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/password-reset")
    public DeliveryResponse passwordReset(@Valid @RequestBody ActionLinkRequest request) {
        var delivery = notifications.passwordReset(request.to(), request.name(), request.url());
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    public record WelcomeRequest(@Email @NotBlank String to, @NotBlank @Size(max = 150) String name) {}
    public record AppointmentRequest(@Email @NotBlank String to, @NotBlank String name,
            @NotBlank String appointmentCode, @NotBlank String schedule) {}
    public record ActionLinkRequest(@Email @NotBlank String to,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 2048) String url) {}
    public record VerificationCodeRequest(@Email @NotBlank String to,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @jakarta.validation.constraints.Pattern(regexp = "\\d{6}") String code) {}
    public record DeliveryResponse(String id, String status) {}
}
