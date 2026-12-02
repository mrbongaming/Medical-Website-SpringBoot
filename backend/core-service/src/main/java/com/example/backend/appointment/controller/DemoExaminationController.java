package com.example.backend.appointment.controller;

import com.example.backend.appointment.service.DemoExaminationService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/appointments/demo-examination")
public class DemoExaminationController {
    private final DemoExaminationService demo;

    public DemoExaminationController(DemoExaminationService demo) {
        this.demo = demo;
    }

    @PostMapping
    public Map<String, String> create(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("id", demo.create(jwt));
    }
}
