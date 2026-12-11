package com.contactmanager.dto;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
}
