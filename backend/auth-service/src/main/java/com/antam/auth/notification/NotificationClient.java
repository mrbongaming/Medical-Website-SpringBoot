package com.antam.auth.notification;

import com.antam.auth.user.AuthUser;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationClient {
    private static final Logger log = LoggerFactory.getLogger(NotificationClient.class);
    private final RestClient client;
    private final String internalKey;

    public NotificationClient(RestClient.Builder builder,
            @Value("${app.notification.url}") String baseUrl,
            @Value("${app.notification.internal-key}") String internalKey) {
        this.client = builder.baseUrl(baseUrl).build();
        this.internalKey = internalKey;
    }

    public void sendWelcome(AuthUser user) {
        send("/internal/emails/welcome",
                Map.of("to", user.getEmail(), "name", user.getFullName()), "chào mừng", user);
    }

    public void sendEmailVerification(AuthUser user, String verificationUrl) {
        send("/internal/emails/verify-email",
                Map.of("to", user.getEmail(), "name", user.getFullName(), "url", verificationUrl),
                "xác minh", user);
    }

    public void sendPasswordReset(AuthUser user, String resetUrl) {
        send("/internal/emails/password-reset",
                Map.of("to", user.getEmail(), "name", user.getFullName(), "url", resetUrl),
                "đặt lại mật khẩu", user);
    }

    private void send(String path, Map<String, String> body, String kind, AuthUser user) {
        try {
            client.post().uri(path)
                    .header("X-Internal-Key", internalKey)
                    .body(body)
                    .retrieve().toBodilessEntity();
        } catch (RuntimeException exception) {
            log.warn("Không thể gửi email {} cho {}: {}", kind, user.getEmail(), exception.getMessage());
        }
    }
}
