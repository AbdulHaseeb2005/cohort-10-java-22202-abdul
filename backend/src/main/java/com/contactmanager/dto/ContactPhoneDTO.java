package com.contactmanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContactPhoneDTO(

        @NotBlank(message = "phone label is required")
        @Size(max = 30, message = "phone label must be at most 30 characters")
        String label,

        @NotBlank(message = "phone is required")
        @Pattern(regexp = "^(?=(?:\\D*\\d){7,20}\\D*$)[\\d+()\\-\\s]{1,20}$",
                message = "phone must contain 7-20 digits and may include +, -, spaces or parentheses")
        String phone
) {
}
