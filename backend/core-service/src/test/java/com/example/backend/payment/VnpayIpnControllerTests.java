package com.example.backend.payment;

import com.example.backend.appointment.entity.Appointment;
import com.example.backend.appointment.entity.AppointmentRecipient;
import com.example.backend.appointment.repository.AppointmentRepository;
import com.example.backend.payment.message.PaymentNotificationOutboxWriter;
import com.example.backend.user.entity.UserAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VnpayIpnControllerTests {
    @Mock private PaymentAttemptRepository payments;
    @Mock private AppointmentRepository appointments;
    @Mock private VnpayPaymentGateway gateway;
    @Mock private PaymentNotificationOutboxWriter notifications;
    @Mock private PaymentAttempt attempt;
    @Mock private Appointment appointment;
    @Mock private AppointmentRecipient recipient;
    @Mock private UserAccount bookedBy;
    @Mock private PaymentRepository receiptRepository;
    @Mock private com.example.backend.branch.entity.Branch branch;

    private VnpayIpnController controller;

    @BeforeEach
    void setUp() {
        controller = new VnpayIpnController(payments, appointments, gateway, notifications, receiptRepository);
        when(gateway.verify(org.mockito.ArgumentMatchers.anyMap())).thenReturn(true);
        when(payments.findByIdForUpdate("attempt")).thenReturn(Optional.of(attempt));
        when(attempt.getStatus()).thenReturn("pending");
        when(attempt.getAmount()).thenReturn(new BigDecimal("1000"));
        when(attempt.getAppointment()).thenReturn(appointment);
        when(appointment.getId()).thenReturn("appointment");
        when(appointments.findByIdForUpdate("appointment")).thenReturn(Optional.of(appointment));
        when(appointment.getStatus()).thenReturn("awaiting_payment");
        when(appointment.getPaymentStatus()).thenReturn("pending");
        var future = OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(10);
        when(attempt.getExpiresAt()).thenReturn(future);
        org.mockito.Mockito.lenient().when(appointment.getSlotHoldExpiresAt()).thenReturn(future);
    }

    @Test
    void queuesAppointmentConfirmationAfterSuccessfulPayment() {
        when(appointment.getRecipient()).thenReturn(recipient);
        when(recipient.getFullName()).thenReturn("Patient Name");
        when(appointment.getBookedBy()).thenReturn(bookedBy);
        when(bookedBy.getId()).thenReturn("user-id");
        when(appointment.getAppointmentDate()).thenReturn(LocalDate.of(2030, 1, 2));
        when(appointment.getAppointmentTime()).thenReturn(LocalTime.of(9, 30));
        when(attempt.getId()).thenReturn("attempt");
        when(appointment.getBranch()).thenReturn(branch);
        when(branch.getId()).thenReturn("branch-1");

        var response = controller.ipn(callback("00", "00"));

        assertThat(response).containsEntry("RspCode", "00");
        verify(notifications).appointmentConfirmed(
                "user-id", "Patient Name", "appointment", "2030-01-02 lúc 09:30");
        var receipt = org.mockito.ArgumentCaptor.forClass(Payment.class);
        verify(receiptRepository).save(receipt.capture());
        assertThat(receipt.getValue().getId()).isEqualTo("vnpay-attempt");
        assertThat(receipt.getValue().getAppointmentId()).isEqualTo("appointment");
        assertThat(receipt.getValue().getBranchId()).isEqualTo("branch-1");
        assertThat(receipt.getValue().getAmount()).isEqualTo(new BigDecimal("1000"));
        assertThat(receipt.getValue().getMethod()).isEqualTo("vnpay");
        assertThat(receipt.getValue().getPurpose()).isEqualTo("booking_prepayment");
    }

    @Test
    void doesNotQueueAppointmentConfirmationWhenPaymentFails() {
        controller.ipn(callback("24", "02"));

        verifyNoInteractions(notifications);
        verifyNoInteractions(receiptRepository);
    }

    @Test
    void recordsLateSuccessfulPaymentForRefundWithoutConfirmingSlot() {
        when(attempt.getExpiresAt())
                .thenReturn(OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusMinutes(1));
        when(attempt.getId()).thenReturn("attempt");
        when(appointment.getBranch()).thenReturn(branch);

        var response = controller.ipn(callback("00", "00"));

        assertThat(response).containsEntry("RspCode", "00");
        verify(appointment).markLatePaymentForRefund();
        verify(appointment, org.mockito.Mockito.never()).confirmBookingPayment();
        verify(attempt).markPaid("transaction");
        verifyNoInteractions(notifications);
        verify(receiptRepository).save(org.mockito.ArgumentMatchers.any(Payment.class));
    }

    private static Map<String, String> callback(String responseCode, String transactionStatus) {
        return Map.of(
                "vnp_TxnRef", "attempt",
                "vnp_Amount", "100000",
                "vnp_TransactionNo", "transaction",
                "vnp_ResponseCode", responseCode,
                "vnp_TransactionStatus", transactionStatus);
    }
}
