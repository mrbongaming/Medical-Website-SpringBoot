package com.example.backend.payment;

import com.example.backend.appointment.entity.Appointment;
import com.example.backend.branch.entity.Branch;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "payments")
public class Payment {
    @Id private String id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "appointment_id") private Appointment appointment;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "branch_id") private Branch branch;
    private BigDecimal amount;
    @Column(name = "payment_date") private LocalDate paymentDate;
    private String method;
    private String reference;
    @Column(name = "created_by") private String createdBy;
    @Column(name = "created_at") private OffsetDateTime createdAt;
    private String purpose;

    protected Payment() {}

    public static Payment vnpayBookingPrepayment(
            String id, Appointment appointment, BigDecimal amount, String reference, LocalDate paymentDate) {
        var payment = new Payment();
        payment.id = id;
        payment.appointment = appointment;
        payment.branch = appointment.getBranch();
        payment.amount = amount;
        payment.paymentDate = paymentDate;
        payment.method = "vnpay";
        payment.reference = reference;
        payment.createdBy = "vnpay-ipn";
        payment.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        payment.purpose = "booking_prepayment";
        return payment;
    }

    public String getId() { return id; }
    public String getAppointmentId() { return appointment.getId(); }
    public String getBranchId() { return branch.getId(); }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public String getMethod() { return method; }
    public String getReference() { return reference; }
    public String getCreatedBy() { return createdBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public String getPurpose() { return purpose; }
}
