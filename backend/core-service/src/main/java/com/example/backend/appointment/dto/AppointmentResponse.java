package com.example.backend.appointment.dto;

import com.example.backend.appointment.entity.Appointment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;

public record AppointmentResponse(
        String id,
        String patientId,
        String patientName,
        String phone,
        String branchId,
        String doctorId,
        String departmentId,
        String specialtyId,
        String packageId,
        String bookingMode,
        LocalDate date,
        LocalTime time,
        String status,
        String serviceName,
        BigDecimal quotedPrice,
        String paymentStatus,
        BigDecimal prepaymentAmount,
        OffsetDateTime slotHoldExpiresAt,
        String reason,
        LocalDateTime receivedAt) {

    public static AppointmentResponse from(Appointment appointment, LocalDateTime receivedAt) {
        var recipient = appointment.getRecipient();
        var patient = appointment.getBookedBy();
        return new AppointmentResponse(
                appointment.getId(),
                patient.getId(),
                recipient == null ? patient.getName() : recipient.getFullName(),
                recipient == null ? patient.getPhone() : recipient.getPhone(),
                appointment.getBranch().getId(),
                appointment.getDoctor() == null ? null : appointment.getDoctor().getId(),
                appointment.getDepartment().getId(),
                appointment.getSpecialty().getId(),
                appointment.getExamPackage() == null ? null : appointment.getExamPackage().getId(),
                appointment.getBookingMode(),
                appointment.getAppointmentDate(),
                appointment.getAppointmentTime(),
                appointment.getStatus(),
                appointment.getServiceName(),
                appointment.getQuotedPrice(),
                appointment.getPaymentStatus(),
                appointment.getPrepaymentAmount(),
                appointment.getSlotHoldExpiresAt(),
                appointment.getReason(),
                receivedAt);
    }
}
