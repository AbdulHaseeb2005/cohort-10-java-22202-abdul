package com.contactmanager.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserRegistrationRequest(

        @NotBlank(message = "firstName is required")
        @Size(max = 50, message = "firstName must be at most 50 characters")
        String firstName,

        @NotBlank(message = "lastName is required")
        @Size(max = 50, message = "lastName must be at most 50 characters")
        String lastName,

        @Email(message = "email must be a valid address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email,

        @Pattern(regexp = "^(?=(?:\\D*\\d){7,20}\\D*$)[\\d+()\\-\\s]{1,20}$",
                message = "phone must contain 7-20 digits and may include +, -, spaces or parentheses")
        String phone,

        @NotBlank(message = "password is required")
        @Size(min = 8, max = 100, message = "password must be between 8 and 100 characters")
        String password
) {

    @AssertTrue(message = "either email or phone must be provided")
    public boolean isEmailOrPhonePresent() {
        boolean hasEmail = email != null && !email.isBlank();
        boolean hasPhone = phone != null && !phone.isBlank();
        return hasEmail || hasPhone;
    }

    @AssertTrue(message = "password must be at most 72 bytes when UTF-8 encoded")
    public boolean isPasswordWithinByteLimit() {
        return password == null
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
    }
}
