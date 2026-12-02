package com.example.backend.payment;

import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.payment.message.PaymentNotificationOutboxWriter;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/payments/vnpay")
public class VnpayIpnController {
    private final PaymentAttemptRepository repository;
    private final AppointmentRepository appointmentRepository;
    private final VnpayPaymentGateway gateway;
    private final PaymentNotificationOutboxWriter notifications;
    private final JdbcTemplate jdbc;

    public VnpayIpnController(
            PaymentAttemptRepository repository,
            AppointmentRepository appointmentRepository,
            VnpayPaymentGateway gateway,
            PaymentNotificationOutboxWriter notifications,
            JdbcTemplate jdbc) {
        this.repository = repository;
        this.appointmentRepository = appointmentRepository;
        this.gateway = gateway;
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, String>> status(@RequestParam String txnRef) {
        if (txnRef.isBlank()) {
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).build();
        }
        var attempt = repository.findById(txnRef).orElse(null);
        if (attempt == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of("code", "payment_attempt_not_found", "status", "not_found"));
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("status", "paid".equals(attempt.getStatus())
                        && attempt.getAppointment() != null
                        && "refund_pending".equals(attempt.getAppointment().getPaymentStatus())
                        ? "refund_pending" : attempt.getStatus()));
    }

    @GetMapping("/ipn")
    @Transactional
    public Map<String, String> ipn(@RequestParam Map<String, String> parameters) {
        if (!gateway.verify(parameters)) return response("97", "Invalid checksum");
        var attempt = repository.findByIdForUpdate(parameters.getOrDefault("vnp_TxnRef", "")).orElse(null);
        if (attempt == null) return response("01", "Order not found");
        if ("paid".equals(attempt.getStatus())) return response("02", "Order already confirmed");
        if (!"pending".equals(attempt.getStatus()) && !"expired".equals(attempt.getStatus()))
            return response("02", "Order already finalized");

        var expectedAmount = attempt.getAmount().movePointRight(2).toBigIntegerExact().toString();
        if (!expectedAmount.equals(parameters.get("vnp_Amount"))) {
            return response("04", "Invalid amount");
        }
        var appointment = appointmentRepository.findByIdForUpdate(attempt.getAppointment().getId()).orElse(null);
        if (appointment == null) return response("01", "Appointment not found");
        var now = OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var holdExpiresAt = appointment.getSlotHoldExpiresAt();
        boolean successful = "00".equals(parameters.get("vnp_ResponseCode"))
                && "00".equals(parameters.get("vnp_TransactionStatus"));
        boolean payable = "pending".equals(attempt.getStatus())
                && "awaiting_payment".equals(appointment.getStatus())
                && "pending".equals(appointment.getPaymentStatus())
                && attempt.getExpiresAt() != null
                && attempt.getExpiresAt().isAfter(now)
                && holdExpiresAt != null
                && holdExpiresAt.isAfter(now);
        if (!payable && !successful) {
            attempt.markExpired();
            appointment.expireBookingPayment();
            return response("02", "Payment attempt expired or appointment is no longer payable");
        }

        var transactionId = parameters.getOrDefault("vnp_TransactionNo", "");
        if (successful) {
            attempt.markPaid(transactionId);
            if (payable) appointment.confirmBookingPayment();
            else appointment.markLatePaymentForRefund();
            jdbc.update("insert into payments (id, appointment_id, branch_id, amount, payment_date, "
                            + "method, reference, created_by, created_at, purpose) "
                            + "values (?, ?, ?, ?, ?, 'vnpay', ?, 'vnpay-ipn', utc_timestamp(6), 'booking_prepayment')",
                    "vnpay-" + attempt.getId(), appointment.getId(), appointment.getBranch().getId(),
                    attempt.getAmount(), now.toLocalDate(), attempt.getId());
            if (!payable) return response("00", "Late payment recorded for refund");
            var recipient = appointment.getRecipient();
            var patientName = recipient == null
                    ? appointment.getBookedBy().getName()
                    : recipient.getFullName();
            var schedule = appointment.getAppointmentDate()
                    + (appointment.getAppointmentTime() == null
                            ? ""
                            : " lúc " + appointment.getAppointmentTime());
            notifications.appointmentConfirmed(
                    appointment.getBookedBy().getId(), patientName, appointment.getId(), schedule);
        } else {
            attempt.markFailed(transactionId);
        }
        return response("00", "Confirm success");
    }

    private static Map<String, String> response(String code, String message) {
        return Map.of("RspCode", code, "Message", message);
    }
}
