package com.example.backend.appointment.repository;

import com.example.backend.appointment.entity.Appointment;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<Appointment, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select appointment from Appointment appointment where appointment.id = :id")
    Optional<Appointment> findByIdForUpdate(@Param("id") String id);

    @EntityGraph(attributePaths = {
        "bookedBy", "branch", "doctor", "department", "specialty", "examPackage", "recipient"
    })
    List<Appointment> findAllByBookedByIdOrderByAppointmentDateDescAppointmentTimeDesc(String userId);

    @EntityGraph(attributePaths = {
        "bookedBy", "branch", "doctor", "department", "specialty", "examPackage", "recipient"
    })
    @Query("""
            select appointment from Appointment appointment
            where appointment.branch.id = :branchId
            order by appointment.appointmentDate desc, appointment.appointmentTime desc
            """)
    List<Appointment> findAllForBranch(@Param("branchId") String branchId);

    @EntityGraph(attributePaths = {
        "bookedBy", "branch", "doctor", "department", "specialty", "examPackage", "recipient"
    })
    @Query("""
            select appointment from Appointment appointment
            where appointment.doctor.id = :doctorId
            order by appointment.appointmentDate desc, appointment.appointmentTime desc
            """)
    List<Appointment> findAllForDoctor(@Param("doctorId") String doctorId);

    @EntityGraph(attributePaths = {
        "bookedBy", "branch", "doctor", "department", "specialty", "examPackage", "recipient"
    })
    @Query("""
            select appointment from Appointment appointment
            order by appointment.appointmentDate desc, appointment.appointmentTime desc
            """)
    List<Appointment> findAllForAdministrators();

    @EntityGraph(attributePaths = {"doctor"})
    List<Appointment> findAllByAppointmentDateBetweenAndDoctorIsNotNull(LocalDate from, LocalDate to);

    @Query("""
            select appointment.appointmentTime from Appointment appointment
            where appointment.bookedBy.id = :patientId
              and appointment.appointmentDate = :date
              and appointment.appointmentTime is not null
              and appointment.id <> :appointmentId
              and appointment.status in ('awaiting_payment', 'pending', 'confirmed', 'completed')
              and (appointment.status <> 'pending' or appointment.paymentStatus = 'paid')
            """)
    List<java.time.LocalTime> findLiveAppointmentTimes(
            @Param("patientId") String patientId,
            @Param("date") LocalDate date,
            @Param("appointmentId") String appointmentId);

    @Query("""
            select appointment.appointmentTime from Appointment appointment
            where appointment.branch.id = :branchId
              and appointment.bookingMode = 'facility'
              and appointment.appointmentDate = :date
              and appointment.appointmentTime is not null
              and appointment.id <> :appointmentId
              and (appointment.status in ('awaiting_payment', 'confirmed')
                   or (appointment.status = 'pending' and appointment.paymentStatus = 'paid'))
            """)
    List<LocalTime> findReservedFacilityTimes(
            @Param("branchId") String branchId,
            @Param("date") LocalDate date,
            @Param("appointmentId") String appointmentId);

    @Query("""
            select appointment from Appointment appointment
            where appointment.branch.id = :branchId
              and appointment.bookingMode = 'facility'
              and appointment.appointmentDate between :from and :to
              and appointment.appointmentTime is not null
              and (appointment.status in ('awaiting_payment', 'confirmed')
                   or (appointment.status = 'pending' and appointment.paymentStatus = 'paid'))
            """)
    List<Appointment> findReservedFacilityBookingsBetween(
            @Param("branchId") String branchId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @Query("""
            select appointment from Appointment appointment
            where appointment.bookedBy.id = :patientId
              and appointment.appointmentDate between :from and :to
              and appointment.appointmentTime is not null
              and appointment.status in ('awaiting_payment', 'pending', 'confirmed', 'completed')
              and (appointment.status <> 'pending' or appointment.paymentStatus = 'paid')
            """)
    List<Appointment> findLivePatientBookingsBetween(
            @Param("patientId") String patientId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);
}
