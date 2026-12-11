package com.contactmanager;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Contact Management System backend.
 *
 * @SpringBootApplication enables component scanning, auto-configuration and
 * lets Spring Boot start the embedded web server.
 */
@SpringBootApplication
public class ContactManagementSystem {

    public static void main(String[] args) {
        SpringApplication.run(ContactManagementSystem.class, args);
    }
}
