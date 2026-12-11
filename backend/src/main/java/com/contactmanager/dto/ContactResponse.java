package com.contactmanager.dto;

import java.time.Instant;
import java.util.List;

public record ContactResponse(
        Long id,
        String firstName,
        String lastName,
        String title,
        List<ContactEmailDTO> emails,
        List<ContactPhoneDTO> phones,
        Instant createdAt
) {
}
