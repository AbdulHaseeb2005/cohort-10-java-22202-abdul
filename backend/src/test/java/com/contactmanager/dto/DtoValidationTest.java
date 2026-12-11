package com.contactmanager.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DtoValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static int violationsFor(Object dto) {
        Set<ConstraintViolation<Object>> violations = validator.validate(dto);
        return violations.size();
    }

    @Test
    void phoneMadeOnlyOfSymbolsIsRejected() {
        assertThat(violationsFor(new ContactPhoneDTO("mobile", "+++++++"))).isNotZero();
        assertThat(violationsFor(
                new UserRegistrationRequest("Jane", "Doe", null, "+++++++", "password123")))
                .isNotZero();
    }

    @Test
    void phoneWithSevenDigitsAndFormattingIsAccepted() {
        assertThat(violationsFor(new ContactPhoneDTO("mobile", "+1 (234) 567-89-01"))).isZero();
        assertThat(violationsFor(
                new UserRegistrationRequest("Jane", "Doe", null, "+1 (234) 567-89-01", "password123")))
                .isZero();
    }

    @Test
    void passwordWithinSeventyTwoBytesIsAccepted() {
        assertThat(violationsFor(
                new UserRegistrationRequest("Jane", "Doe", "jane@example.com", null, "a".repeat(72))))
                .isZero();
    }

    @Test
    void registrationPasswordOverSeventyTwoBytesIsRejected() {
        String tooLong = "a".repeat(73);
        assertThat(violationsFor(
                new UserRegistrationRequest("Jane", "Doe", "jane@example.com", null, tooLong)))
                .isNotZero();
    }

    @Test
    void loginPasswordOverSeventyTwoBytesIsRejected() {
        assertThat(violationsFor(new LoginRequest("jane@example.com", "a".repeat(73)))).isNotZero();
        assertThat(violationsFor(new LoginRequest("jane@example.com", "a".repeat(72)))).isZero();
    }

    @Test
    void nullEmailEntryIsRejected() {
        ContactRequest request = new ContactRequest(
                "Jane", "Doe", null,
                java.util.Collections.singletonList(null),
                null);

        assertThat(violationsFor(request)).isNotZero();
    }
}
