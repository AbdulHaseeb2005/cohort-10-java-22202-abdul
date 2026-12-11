package com.contactmanager.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContactEmailDTO(

        @NotBlank(message = "email label is required")
        @Size(max = 30, message = "email label must be at most 30 characters")
        String label,

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email
) {
}
