package com.example.backend.branch.service;

import com.example.backend.branch.entity.Branch;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class BranchOperatingSchedule {
    private final ObjectMapper mapper;

    public BranchOperatingSchedule(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public boolean isOpen(Branch branch, LocalDate date) {
        if (!branch.isActive() || branch.getServiceOpen() == null || branch.getServiceClose() == null
                || ChronoUnit.MINUTES.between(branch.getServiceOpen(), branch.getServiceClose()) <= 0) {
            return false;
        }
        String details = branch.getDetails();
        if (details == null || details.isBlank()) return true;
        try {
            JsonNode settings = mapper.readTree(details);
            if (settings.isTextual()) settings = mapper.readTree(settings.asText());
            for (JsonNode closedDate : settings.path("closedDates")) {
                if (date.toString().equals(closedDate.asText())) return false;
            }
            for (JsonNode closedWeekday : settings.path("closedWeekdays")) {
                if (date.getDayOfWeek().getValue() == closedWeekday.asInt(-1)) return false;
            }
            return true;
        } catch (JacksonException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lịch hoạt động của cơ sở chưa hợp lệ.", error);
        }
    }
}
