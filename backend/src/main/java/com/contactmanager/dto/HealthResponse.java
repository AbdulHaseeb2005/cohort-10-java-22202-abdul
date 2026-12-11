package com.contactmanager.dto;

import java.time.Instant;

/**
 * JSON body returned by the health endpoint.
 *
 * A record is an immutable data carrier: Spring serializes its fields
 * directly to JSON.
 */
public record HealthResponse(String status, String application, Instant timestamp) {
}
