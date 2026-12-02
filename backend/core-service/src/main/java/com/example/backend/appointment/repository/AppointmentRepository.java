package com.example.backend.appointment.repository;

import com.example.backend.appointment.entity.Appointment;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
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

    @EntityGraph(attributePaths = {"bookedBy", "branch", "doctor", "department", "specialty", "examPackage"})
    List<Appointment> findAllByBookedByIdOrderByAppointmentDateDescAppointmentTimeDesc(String userId);

    @EntityGraph(attributePaths = {"doctor"})
    List<Appointment> findAllByAppointmentDateBetweenAndDoctorIsNotNull(LocalDate from, LocalDate to);
}
