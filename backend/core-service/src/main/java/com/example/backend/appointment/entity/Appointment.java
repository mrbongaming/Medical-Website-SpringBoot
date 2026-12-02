package com.example.backend.appointment.entity;

import com.example.backend.exampackage.entity.ExamPackage;
import com.example.backend.branch.entity.Branch;
import com.example.backend.department.entity.Department;
import com.example.backend.doctor.entity.Doctor;
import com.example.backend.specialty.entity.Specialty;
import com.example.backend.user.entity.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

@Entity
@Table(name = "appointments")
public class Appointment {
    @Id private String id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "booked_by_user_id") private UserAccount bookedBy;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "branch_id") private Branch branch;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "doctor_id") private Doctor doctor;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "department_id") private Department department;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "specialty_id") private Specialty specialty;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "package_id") private ExamPackage examPackage;
    @OneToOne(mappedBy = "appointment", fetch = FetchType.LAZY) private AppointmentRecipient recipient;
    @Column(name = "booking_mode") private String bookingMode;
    @Column(name = "appointment_date") private LocalDate appointmentDate;
    @Column(name = "appointment_time") private LocalTime appointmentTime;
    private String status;
    @Column(name = "service_name") private String serviceName;
    @Column(name = "quoted_price") private BigDecimal quotedPrice;
    @Column(name = "payment_status") private String paymentStatus;
    @Column(name = "prepayment_amount") private BigDecimal prepaymentAmount;
    @Column(name = "slot_hold_expires_at") private OffsetDateTime slotHoldExpiresAt;
    @Column(name = "duration_minutes") private int durationMinutes;
    @Column(columnDefinition = "text") private String reason;
    @Column(columnDefinition = "text") private String notes;
    private Integer rating;
    @Column(name = "created_at") private OffsetDateTime createdAt;
    @Column(name = "reviewed_at") private OffsetDateTime reviewedAt;
    @Column(name = "reviewed_by") private String reviewedBy;
    @Version private long version;

    protected Appointment() {}

    public static Appointment booking(
            String id,
            UserAccount bookedBy,
            Branch branch,
            Doctor doctor,
            Department department,
            Specialty specialty,
            ExamPackage examPackage,
            String bookingMode,
            LocalDate appointmentDate,
            LocalTime appointmentTime,
            String serviceName,
            BigDecimal price,
            String notes,
            OffsetDateTime createdAt) {
        var appointment = new Appointment();
        appointment.id = id;
        appointment.bookedBy = bookedBy;
        appointment.branch = branch;
        appointment.doctor = doctor;
        appointment.department = department;
        appointment.specialty = specialty;
        appointment.examPackage = examPackage;
        appointment.bookingMode = bookingMode;
        appointment.appointmentDate = appointmentDate;
        appointment.appointmentTime = appointmentTime;
        appointment.status = "pending";
        appointment.serviceName = serviceName;
        appointment.quotedPrice = price;
        appointment.paymentStatus = "not_due";
        appointment.prepaymentAmount = price;
        appointment.durationMinutes = 30;
        appointment.notes = notes;
        appointment.createdAt = createdAt;
        return appointment;
    }

    public String getId() { return id; }
    public UserAccount getBookedBy() { return bookedBy; }
    public Branch getBranch() { return branch; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Specialty getSpecialty() { return specialty; }
    public ExamPackage getExamPackage() { return examPackage; }
    public AppointmentRecipient getRecipient() { return recipient; }
    public String getBookingMode() { return bookingMode; }
    public LocalDate getAppointmentDate() { return appointmentDate; }
    public LocalTime getAppointmentTime() { return appointmentTime; }
    public String getStatus() { return status; }
    public String getServiceName() { return serviceName; }
    public BigDecimal getQuotedPrice() { return quotedPrice; }
    public String getPaymentStatus() { return paymentStatus; }
    public BigDecimal getPrepaymentAmount() { return prepaymentAmount; }
    public OffsetDateTime getSlotHoldExpiresAt() { return slotHoldExpiresAt; }
    public int getDurationMinutes() { return durationMinutes; }
    public String getReason() { return reason; }
    public String getNotes() { return notes; }
    public Integer getRating() { return rating; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public void assignDoctor(Doctor doctor) {
        this.doctor = doctor;
    }

    public void confirmBookingPayment() {
        this.paymentStatus = "paid";
        this.status = "confirmed";
    }

    public void approveForPayment(String reviewerId, OffsetDateTime reviewedAt,
            LocalTime time, OffsetDateTime expiresAt) {
        if (time != null) this.appointmentTime = time;
        this.status = "awaiting_payment";
        this.paymentStatus = "pending";
        this.slotHoldExpiresAt = expiresAt;
        this.reason = "";
        this.reviewedBy = reviewerId;
        this.reviewedAt = reviewedAt;
    }

    public void confirmAppointment(String reviewerId, OffsetDateTime reviewedAt, LocalTime time) {
        this.status = "confirmed";
        if (time != null) this.appointmentTime = time;
        this.reason = "";
        this.reviewedBy = reviewerId;
        this.reviewedAt = reviewedAt;
    }

    public void rejectAppointment(String reviewerId, OffsetDateTime reviewedAt, String reason) {
        this.status = "rejected";
        if ("paid".equals(this.paymentStatus)) this.paymentStatus = "refund_pending";
        this.reason = reason;
        this.reviewedBy = reviewerId;
        this.reviewedAt = reviewedAt;
    }

    public void cancel(String reason) {
        this.status = "cancelled";
        this.reason = reason;
        this.paymentStatus = "paid".equals(paymentStatus) ? "refund_pending" : "expired";
    }

    public void expireBookingPayment() {
        if (!"awaiting_payment".equals(status) || !"pending".equals(paymentStatus)) return;
        this.paymentStatus = "expired";
        this.status = "cancelled";
        this.reason = "Quá 20 phút chưa thanh toán.";
    }

    public void markLatePaymentForRefund() {
        if (!"paid".equals(paymentStatus)) {
            this.status = "cancelled";
            this.paymentStatus = "refund_pending";
            this.reason = "Thanh toán được xác nhận sau khi hết hạn giữ chỗ; cần hoàn tiền.";
        }
    }
}
