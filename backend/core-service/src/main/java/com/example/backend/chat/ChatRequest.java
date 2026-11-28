package com.example.backend.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ChatRequest(
        @NotBlank @Size(max = 600) String message,
        @Size(max = 8) List<@Valid Turn> history) {

    public ChatRequest {
        history = history == null ? List.of() : List.copyOf(history);
    }

    public record Turn(
            @Pattern(regexp = "user|assistant") String role,
            @NotBlank @Size(max = 1200) String content) {}
}
