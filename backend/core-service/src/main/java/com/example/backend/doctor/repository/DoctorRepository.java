package com.example.backend.doctor.repository;

import com.example.backend.doctor.entity.Doctor;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DoctorRepository extends JpaRepository<Doctor, String> {
    @EntityGraph(attributePaths = {"branch", "department", "specialty"})
    List<Doctor> findAllByActiveTrueOrderByName();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select doctor from Doctor doctor
            where doctor.id = :id
              and doctor.branch.id = :branchId
              and doctor.specialty.id = :specialtyId
              and doctor.active = true
            """)
    Optional<Doctor> findActiveForBooking(
            @Param("id") String id,
            @Param("branchId") String branchId,
            @Param("specialtyId") String specialtyId);
}
