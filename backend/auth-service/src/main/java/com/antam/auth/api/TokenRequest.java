package com.antam.auth.api;

import jakarta.validation.constraints.NotBlank;

public record TokenRequest(@NotBlank String token) {}
