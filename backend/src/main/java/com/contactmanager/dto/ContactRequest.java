package com.contactmanager.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Incoming payload for contact creation. Ownership is never accepted from the
 * client; the controller derives it from the authenticated user.
 */
public record ContactRequest(

        @NotBlank(message = "firstName is required")
        @Size(max = 50, message = "firstName must be at most 50 characters")
        String firstName,

        @NotBlank(message = "lastName is required")
        @Size(max = 50, message = "lastName must be at most 50 characters")
        String lastName,

        @Size(max = 100, message = "title must be at most 100 characters")
        String title,

        @Valid
        @Size(max = 20, message = "a contact can have at most 20 email addresses")
        List<@NotNull(message = "email entries must not be null") ContactEmailDTO> emails,

        @Valid
        @Size(max = 20, message = "a contact can have at most 20 phone numbers")
        List<@NotNull(message = "phone entries must not be null") ContactPhoneDTO> phones
) {
}
