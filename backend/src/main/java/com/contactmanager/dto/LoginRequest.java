package com.contactmanager.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

public record LoginRequest(

        @NotBlank(message = "email or phone is required")
        String emailOrPhone,

        @NotBlank(message = "password is required")
        @Size(max = 100, message = "password must be at most 100 characters")
        String password
) {

    @AssertTrue(message = "password must be at most 72 bytes when UTF-8 encoded")
    public boolean isPasswordWithinByteLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
