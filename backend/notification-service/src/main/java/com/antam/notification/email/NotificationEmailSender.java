package com.antam.notification.email;

import org.springframework.stereotype.Service;

import com.antam.notification.email.entity.EmailDelivery;
import com.antam.notification.email.service.EmailService;

@Service
public class NotificationEmailSender {
    private final EmailService emails;

    public NotificationEmailSender(EmailService emails) {
        this.emails = emails;
    }

    public EmailDelivery welcome(String to, String name) {
        return emails.send(to, "Chào mừng đến với Bệnh viện An Tâm",
                "Xin chào " + name + ",\n\nTài khoản của bạn đã được tạo thành công."
                        + " Bạn có thể đăng nhập để đặt và theo dõi lịch khám.\n\nBệnh viện An Tâm",
                "WELCOME");
    }

    public EmailDelivery emailVerification(String to, String name, String code) {
        return emails.send(to, "Xác minh email tài khoản An Tâm",
                "Xin chào " + name + ",\n\nMã xác minh email của bạn là:\n\n"
                        + code + "\n\nMã có hiệu lực trong 2 phút và chỉ dùng được một lần."
                        + " Nếu bạn không đăng ký tài khoản này, hãy bỏ qua email.\n\nBệnh viện An Tâm",
                "EMAIL_VERIFICATION");
    }

    public EmailDelivery passwordReset(String to, String name, String url) {
        return emails.send(to, "Đặt lại mật khẩu tài khoản An Tâm",
                "Xin chào " + name + ",\n\nHãy mở liên kết sau để đặt lại mật khẩu:\n"
                        + url + "\n\nLiên kết có thời hạn và chỉ dùng được một lần."
                        + " Nếu bạn không yêu cầu đổi mật khẩu, hãy bỏ qua email.\n\nBệnh viện An Tâm",
                "PASSWORD_RESET");
    }

    public EmailDelivery appointmentConfirmed(
            String to, String name, String appointmentCode, String schedule) {
        return emails.send(to, "Lịch khám " + appointmentCode + " đã được phê duyệt",
                "Xin chào " + name + ",\n\nLịch khám " + appointmentCode
                        + " đặt vào " + schedule + " đã được nhân viên phê duyệt."
                        + " Vui lòng tiến hành thanh toán để hoàn tất xác nhận lịch khám.\n\nBệnh viện An Tâm",
                "APPOINTMENT_CONFIRMED");
    }

    public EmailDelivery paymentSucceeded(
            String to, String name, String appointmentCode, String schedule) {
        return emails.send(to, "Thanh toán thành công cho lịch khám " + appointmentCode,
                "Xin chào " + name + ",\n\nThanh toán cho lịch khám " + appointmentCode
                        + " đã thành công. Vui lòng đến bệnh viện theo lịch hẹn: "
                        + schedule + ".\n\nBệnh viện An Tâm",
                "PAYMENT_SUCCEEDED");
    }
}
