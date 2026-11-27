package com.antam.auth.api;

import com.antam.auth.notification.NotificationClient;
import com.antam.auth.security.OAuthSuccessHandler;
import com.antam.auth.security.TokenService;
import com.antam.auth.user.UserService;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService users;
    private final TokenService tokens;
    private final NotificationClient notifications;
    private final String frontendUrl;
    private final boolean secureCookie;
    private final String cookieSameSite;

    public AuthController(UserService users, TokenService tokens, NotificationClient notifications,
            @Value("${app.frontend-url}") String frontendUrl,
            @Value("${app.jwt.cookie-secure}") boolean secureCookie,
            @Value("${app.jwt.cookie-same-site}") String cookieSameSite) {
        this.users = users;
        this.tokens = tokens;
        this.notifications = notifications;
        this.frontendUrl = frontendUrl.replaceAll("/$", "");
        this.secureCookie = secureCookie;
        this.cookieSameSite = cookieSameSite;
    }

    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        var issued = users.register(request.email(), request.password(), request.fullName());
        notifications.sendEmailVerification(issued.user(),
                actionUrl("/xac-minh-email", issued.verificationToken()));
        return ResponseEntity.ok(new RegistrationResponse(
                "Đăng ký thành công. Vui lòng kiểm tra email để xác minh tài khoản trước khi đăng nhập.",
                issued.registrationToken()));
    }

    @PostMapping("/email/verify")
    public MessageResponse verifyEmail(@Valid @RequestBody TokenRequest request) {
        var user = users.verifyEmail(request.token());
        notifications.sendWelcome(user);
        return new MessageResponse("Xác minh email thành công. Bạn có thể đăng nhập ngay bây giờ.");
    }

    @PostMapping("/email/resend")
    public MessageResponse resendVerification(@Valid @RequestBody TokenRequest request) {
        var issued = users.resendEmailVerification(request.token());
        notifications.sendEmailVerification(issued.user(),
                actionUrl("/xac-minh-email", issued.token()));
        return new MessageResponse("Đã gửi lại email xác minh trong phiên đăng ký hiện tại.");
    }

    @PostMapping("/password/forgot")
    public MessageResponse forgotPassword(@Valid @RequestBody EmailRequest request) {
        users.requestPasswordReset(request.email()).ifPresent(issued ->
                notifications.sendPasswordReset(issued.user(),
                        actionUrl("/dat-lai-mat-khau", issued.token())));
        return new MessageResponse(
                "Nếu email thuộc một tài khoản hợp lệ, hệ thống đã gửi hướng dẫn đặt lại mật khẩu.");
    }

    @PostMapping("/password/reset")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        users.resetPassword(request.token(), request.password());
        return new MessageResponse("Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.");
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return response(users.authenticate(request.email(), request.password()));
    }

    @GetMapping("/me")
    public AuthResponse.UserView me(@AuthenticationPrincipal Jwt jwt) {
        return new AuthResponse.UserView(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"), null, null, jwt.getClaimAsString("role"));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        var cookie = ResponseCookie.from("ANTAM_TOKEN", "")
                .httpOnly(true).secure(secureCookie).sameSite(cookieSameSite)
                .path("/").maxAge(0).build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }

    private ResponseEntity<AuthResponse> response(com.antam.auth.user.AuthUser user) {
        var token = tokens.issue(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        OAuthSuccessHandler.authCookie(token, secureCookie, cookieSameSite).toString())
                .body(AuthResponse.of(token, user));
    }

    private String actionUrl(String path, String token) {
        return frontendUrl + path + "?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }
}
