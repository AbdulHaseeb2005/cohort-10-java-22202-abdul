package com.contactmanager;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.assertj.core.api.Assertions.assertThat;

class ContactManagementSystemTest {

    @Test
    void applicationClassIsAnnotatedWithSpringBootApplication() {
        assertThat(ContactManagementSystem.class.getAnnotation(SpringBootApplication.class))
                .isNotNull();
    }
}
