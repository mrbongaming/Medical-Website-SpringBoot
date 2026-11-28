package com.antam.notification.email;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/emails")
public class EmailController {
    private final EmailService emails;
    public EmailController(EmailService emails) { this.emails = emails; }

    @PostMapping("/welcome")
    public DeliveryResponse welcome(@Valid @RequestBody WelcomeRequest request) {
        var delivery = emails.send(request.to(), "Chào mừng đến với Bệnh viện An Tâm",
                "Xin chào " + request.name() + ",\n\nTài khoản của bạn đã được tạo thành công."
                        + " Bạn có thể đăng nhập để đặt và theo dõi lịch khám.\n\nBệnh viện An Tâm",
                "WELCOME");
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/appointment-confirmed")
    public DeliveryResponse appointment(@Valid @RequestBody AppointmentRequest request) {
        var delivery = emails.send(request.to(), "Xác nhận lịch khám " + request.appointmentCode(),
                "Xin chào " + request.name() + ",\n\nLịch khám " + request.appointmentCode()
                        + " đã được xác nhận vào " + request.schedule() + ".\n\nBệnh viện An Tâm",
                "APPOINTMENT_CONFIRMED");
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/verify-email")
    public DeliveryResponse verifyEmail(@Valid @RequestBody VerificationCodeRequest request) {
        var delivery = emails.send(request.to(), "Xác minh email tài khoản An Tâm",
                "Xin chào " + request.name() + ",\n\nMã xác minh email của bạn là:\n\n"
                        + request.code() + "\n\nMã có hiệu lực trong 2 phút và chỉ dùng được một lần."
                        + " Nếu bạn không đăng ký tài khoản này, hãy bỏ qua email.\n\nBệnh viện An Tâm",
                "EMAIL_VERIFICATION");
        return new DeliveryResponse(delivery.getId(), delivery.getStatus());
    }

    @PostMapping("/password-reset")
    public DeliveryResponse passwordReset(@Valid @RequestBody ActionLinkRequest request) {
        var delivery = emails.send(request.to(), "Đặt lại mật khẩu tài khoản An Tâm",
                "Xin chào " + request.name() + ",\n\nHãy mở liên kết sau để đặt lại mật khẩu:\n"
                        + request.url() + "\n\nLiên kết có thời hạn và chỉ dùng được một lần."
                        + " Nếu bạn không yêu cầu đổi mật khẩu, hãy bỏ qua email.\n\nBệnh viện An Tâm",
                "PASSWORD_RESET");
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
