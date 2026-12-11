package com.contactmanager.service;

import com.contactmanager.dto.LoginRequest;
import com.contactmanager.dto.LoginResponse;
import com.contactmanager.dto.UserRegistrationRequest;
import com.contactmanager.dto.UserResponse;
import com.contactmanager.entity.User;
import com.contactmanager.exception.DuplicateResourceException;
import com.contactmanager.repository.UserRepository;
import com.contactmanager.security.JwtService;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    /**
     * A fixed, valid BCrypt hash used to keep the unknown-user login path doing
     * the same hashing work as a real verification, so response time does not
     * reveal whether an account exists.
     */
    private static final String DUMMY_PASSWORD_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5B0G1xW9sQm0MlK0yq4VnQ8m3eY1S";

    /** SQLSTATE for a unique-constraint violation (PostgreSQL, H2). */
    private static final String UNIQUE_VIOLATION_STATE = "23505";

    /** Unique constraints whose violation means the account keys already exist. */
    private static final Set<String> ACCOUNT_KEY_CONSTRAINTS =
            Set.of("uk_users_email", "uk_users_phone");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public UserResponse register(UserRegistrationRequest request) {
        String email = normalizeEmail(request.email());
        String phone = normalize(request.phone());

        if (email != null && userRepository.existsByEmail(email)) {
            log.warn("Registration rejected: email already registered");
            throw new DuplicateResourceException("Email is already registered");
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            log.warn("Registration rejected: phone already registered");
            throw new DuplicateResourceException("Phone number is already registered");
        }

        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(request.password()));

        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DataIntegrityViolationException exception) {
            if (!isUniqueViolation(exception)) {
                throw exception;
            }
            log.warn("Registration rejected: concurrent duplicate account");
            throw new DuplicateResourceException("Account is already registered");
        }
        log.info("Registered new user with id={}", saved.getId());

        return new UserResponse(
                saved.getId(),
                saved.getFirstName(),
                saved.getLastName(),
                saved.getEmail(),
                saved.getPhone(),
                saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String identifier = request.emailOrPhone().trim();

        Optional<User> found = userRepository.findByEmail(identifier.toLowerCase(Locale.ROOT));
        if (found.isEmpty()) {
            found = userRepository.findByPhone(identifier);
        }

        User user = found.orElse(null);
        if (user == null) {
            // Still run a BCrypt comparison so the unknown-user path costs the
            // same as a wrong password, avoiding an account-existence timing signal.
            passwordEncoder.matches(request.password(), DUMMY_PASSWORD_HASH);
            log.warn("Authentication failed");
            throw new BadCredentialsException("Invalid credentials");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Authentication failed");
            throw new BadCredentialsException("Invalid credentials");
        }

        String token = jwtService.generateToken(String.valueOf(user.getId()));
        log.info("Authentication succeeded for userId={}", user.getId());

        return new LoginResponse(token, "Bearer", jwtService.getExpirationSeconds());
    }

    /**
     * True only when the failure is a unique-constraint violation on one of the
     * account keys, so unrelated integrity errors (including unique violations
     * on other constraints) are not misreported as a conflict.
     */
    private static boolean isUniqueViolation(DataIntegrityViolationException exception) {
        boolean uniqueState = false;
        String constraintName = null;
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException
                    && UNIQUE_VIOLATION_STATE.equals(sqlException.getSQLState())) {
                uniqueState = true;
            }
            if (cause instanceof ConstraintViolationException constraintViolation
                    && constraintViolation.getConstraintName() != null) {
                constraintName = constraintViolation.getConstraintName();
            }
        }
        if (!uniqueState) {
            return false;
        }
        // A unique violation on a known account-key constraint is a conflict;
        // when the constraint is missing or names an unrelated constraint, it
        // is not an account key and must be rethrown.
        return constraintName != null && ACCOUNT_KEY_CONSTRAINTS.contains(constraintName);
    }

    private static String normalizeEmail(String value) {
        String normalized = normalize(value);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
