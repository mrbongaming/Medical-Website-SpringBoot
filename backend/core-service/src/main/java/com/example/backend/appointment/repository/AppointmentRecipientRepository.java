package com.example.backend.appointment.repository;

import com.example.backend.appointment.entity.AppointmentRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRecipientRepository extends JpaRepository<AppointmentRecipient, String> {}
