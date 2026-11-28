package com.antam.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerificationCodeRequest(
        @NotBlank
        @Pattern(regexp = "\\d{6}", message = "Mã xác minh phải gồm đúng 6 chữ số.")
        String code) {}
