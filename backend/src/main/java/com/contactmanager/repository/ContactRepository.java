package com.contactmanager.repository;

import com.contactmanager.entity.Contact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    List<Contact> findAllByUserId(Long userId);

    Optional<Contact> findByIdAndUserId(Long id, Long userId);
}
