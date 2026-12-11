package com.contactmanager.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Minimal HS256 JWT producer/validator.
 *
 * The signing secret is read from the JWT_SECRET environment variable and is
 * never stored in the repository.
 */
@Service
public class JwtService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final byte[] secret;
    private final long expirationMs;
    private final ObjectMapper objectMapper;

    public JwtService(@Value("${JWT_SECRET:}") String secret,
                      @Value("${JWT_EXPIRATION_MS:3600000}") long expirationMs,
                      ObjectMapper objectMapper) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable is required");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationMs = expirationMs;
        this.objectMapper = objectMapper;
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }

    public String generateToken(String subject) {
        try {
            Instant now = Instant.now();
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", subject);
            payload.put("iat", now.getEpochSecond());
            payload.put("exp", now.plusMillis(expirationMs).getEpochSecond());

            String headerPart = encode(objectMapper.writeValueAsBytes(header));
            String payloadPart = encode(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerPart + "." + payloadPart;
            return signingInput + "." + sign(signingInput);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate JWT", exception);
        }
    }

    public String extractSubject(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new IllegalArgumentException("Malformed token");
            }

            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = sign(signingInput).getBytes(StandardCharsets.UTF_8);
            byte[] provided = parts[2].getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expected, provided)) {
                throw new IllegalArgumentException("Invalid signature");
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> payload =
                    objectMapper.readValue(DECODER.decode(parts[1]), Map.class);

            Object expiration = payload.get("exp");
            if (!(expiration instanceof Number number)
                    || Instant.now().getEpochSecond() >= number.longValue()) {
                throw new IllegalArgumentException("Token expired");
            }

            Object subject = payload.get("sub");
            if (subject == null) {
                throw new IllegalArgumentException("Missing subject");
            }
            return subject.toString();
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid token", exception);
        }
    }

    public boolean isValid(String token) {
        try {
            extractSubject(token);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String sign(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return encode(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not sign JWT", exception);
        }
    }

    private static String encode(byte[] bytes) {
        return ENCODER.encodeToString(bytes);
    }
}
