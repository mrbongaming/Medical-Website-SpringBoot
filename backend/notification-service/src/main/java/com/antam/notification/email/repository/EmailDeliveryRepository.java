package com.antam.notification.email.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.antam.notification.email.entity.EmailDelivery;

public interface EmailDeliveryRepository extends JpaRepository<EmailDelivery, String> {}
