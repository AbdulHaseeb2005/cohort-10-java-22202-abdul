package com.contactmanager.service;

import com.contactmanager.dto.ContactEmailDTO;
import com.contactmanager.dto.ContactPhoneDTO;
import com.contactmanager.dto.ContactRequest;
import com.contactmanager.dto.ContactResponse;
import com.contactmanager.entity.Contact;
import com.contactmanager.entity.ContactEmail;
import com.contactmanager.entity.ContactPhone;
import com.contactmanager.entity.User;
import com.contactmanager.exception.ResourceNotFoundException;
import com.contactmanager.repository.ContactRepository;
import com.contactmanager.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ContactService {

    private static final Logger log = LoggerFactory.getLogger(ContactService.class);

    private final ContactRepository contactRepository;
    private final UserRepository userRepository;

    public ContactService(ContactRepository contactRepository, UserRepository userRepository) {
        this.contactRepository = contactRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ContactResponse create(ContactRequest request, Long userId) {
        User owner = userRepository.findById(userId).orElseThrow(() -> {
            log.warn("Contact creation rejected: authenticated user not found");
            return new UsernameNotFoundException("Authenticated user not found");
        });

        Contact contact = new Contact();
        contact.setFirstName(request.firstName().trim());
        contact.setLastName(request.lastName().trim());
        contact.setTitle(normalize(request.title()));
        contact.setUser(owner);

        if (request.emails() != null) {
            for (ContactEmailDTO dto : request.emails()) {
                ContactEmail email = new ContactEmail();
                email.setLabel(dto.label().trim());
                email.setEmail(dto.email().trim().toLowerCase(Locale.ROOT));
                contact.addEmail(email);
            }
        }

        if (request.phones() != null) {
            for (ContactPhoneDTO dto : request.phones()) {
                ContactPhone phone = new ContactPhone();
                phone.setLabel(dto.label().trim());
                phone.setPhone(dto.phone().trim());
                contact.addPhone(phone);
            }
        }

        Contact saved = contactRepository.save(contact);
        log.info("Created contact id={} for userId={}", saved.getId(), userId);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ContactResponse> getContacts(Long userId) {
        List<Contact> contacts = contactRepository.findAllByUserId(userId);
        log.info("Retrieved {} contacts for userId={}", contacts.size(), userId);
        return contacts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ContactResponse getContact(Long contactId, Long userId) {
        Contact contact = contactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> {
                    log.warn("Contact id={} not found for userId={}", contactId, userId);
                    return new ResourceNotFoundException("Contact not found");
                });
        log.info("Retrieved contact id={} for userId={}", contactId, userId);
        return toResponse(contact);
    }

    private ContactResponse toResponse(Contact contact) {
        List<ContactEmailDTO> emails = contact.getEmails().stream()
                .map(email -> new ContactEmailDTO(email.getLabel(), email.getEmail()))
                .toList();
        List<ContactPhoneDTO> phones = contact.getPhones().stream()
                .map(phone -> new ContactPhoneDTO(phone.getLabel(), phone.getPhone()))
                .toList();

        return new ContactResponse(
                contact.getId(),
                contact.getFirstName(),
                contact.getLastName(),
                contact.getTitle(),
                emails,
                phones,
                contact.getCreatedAt());
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
