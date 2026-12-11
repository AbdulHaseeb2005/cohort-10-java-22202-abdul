package com.contactmanager.dto;

import java.time.Instant;

/**
 * Public representation of a user. Never contains the password hash.
 */
public record UserResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        Instant createdAt
) {
}
