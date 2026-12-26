package com.contactmanager.service;

import com.contactmanager.dto.ContactEmailDTO;
import com.contactmanager.dto.ContactPageResponse;
import com.contactmanager.dto.ContactPhoneDTO;
import com.contactmanager.dto.ContactRequest;
import com.contactmanager.dto.ContactResponse;
import com.contactmanager.entity.Contact;
import com.contactmanager.entity.ContactEmail;
import com.contactmanager.entity.ContactPhone;
import com.contactmanager.entity.User;
import com.contactmanager.exception.InvalidRequestException;
import com.contactmanager.exception.ResourceNotFoundException;
import com.contactmanager.repository.ContactRepository;
import com.contactmanager.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ContactService {

    private static final Logger log = LoggerFactory.getLogger(ContactService.class);
    private static final int EMAIL_MAX_LENGTH = 255;
    private static final int SEARCH_MAX_LENGTH = 100;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Sort CONTACT_SORT =
            Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("id"));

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
                email.setEmail(normalizeEmail(dto.email()));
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

    @Transactional
    public ContactResponse update(Long contactId, ContactRequest request, Long userId) {
        Contact contact = contactRepository.findByIdAndUserIdForUpdate(contactId, userId)
                .orElseThrow(() -> {
                    log.warn("Contact id={} not found for userId={}", contactId, userId);
                    return new ResourceNotFoundException("Contact not found");
                });

        contact.setFirstName(request.firstName().trim());
        contact.setLastName(request.lastName().trim());
        contact.setTitle(normalize(request.title()));
        replaceEmails(contact, request.emails());
        replacePhones(contact, request.phones());

        Contact saved = contactRepository.save(contact);
        log.info("Updated contact id={} for userId={}", saved.getId(), userId);

        return toResponse(saved);
    }

    @Transactional
    public void delete(Long contactId, Long userId) {
        Contact contact = contactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> {
                    log.warn("Contact id={} not found for userId={}", contactId, userId);
                    return new ResourceNotFoundException("Contact not found");
                });

        contactRepository.delete(contact);
        log.info("Deleted contact id={} for userId={}", contactId, userId);
    }

    @Transactional(readOnly = true)
    public List<ContactResponse> getContacts(Long userId) {
        List<Contact> contacts = contactRepository.findAllByUserId(userId);
        log.info("Retrieved {} contacts for userId={}", contacts.size(), userId);
        return contacts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ContactResponse> getContacts(Long userId, String search) {
        String query = normalizeSearch(search);
        if (query == null) {
            return getContacts(userId);
        }
        List<Contact> contacts = contactRepository.searchByUserId(userId, query);
        log.info("Retrieved {} contacts for userId={} matching search", contacts.size(), userId);
        return contacts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ContactPageResponse getContacts(Long userId, String search, int page, int size) {
        validatePagination(page, size);
        String query = normalizeSearch(search);

        Page<Contact> contacts;
        if (query == null) {
            contacts = contactRepository.findByUserId(userId, PageRequest.of(page, size, CONTACT_SORT));
        } else {
            contacts = contactRepository.searchPageByUserId(userId, query, PageRequest.of(page, size));
        }

        log.info("Retrieved {} contacts for userId={} page={} size={}",
                contacts.getNumberOfElements(), userId, page, size);
        return toPageResponse(contacts);
    }

    @Transactional(readOnly = true)
    public List<ContactResponse> getContactsAfterId(Long userId, Long afterId, int size) {
        validatePagination(0, size);
        List<Contact> contacts = contactRepository.findByUserIdAndIdGreaterThanOrderByIdAsc(
                userId, afterId, PageRequest.of(0, size));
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

    private static void replaceEmails(Contact contact, List<ContactEmailDTO> emails) {
        contact.getEmails().clear();
        if (emails == null) {
            return;
        }
        for (ContactEmailDTO dto : emails) {
            ContactEmail email = new ContactEmail();
            email.setLabel(dto.label().trim());
            email.setEmail(normalizeEmail(dto.email()));
            contact.addEmail(email);
        }
    }

    private static void replacePhones(Contact contact, List<ContactPhoneDTO> phones) {
        contact.getPhones().clear();
        if (phones == null) {
            return;
        }
        for (ContactPhoneDTO dto : phones) {
            ContactPhone phone = new ContactPhone();
            phone.setLabel(dto.label().trim());
            phone.setPhone(dto.phone().trim());
            contact.addPhone(phone);
        }
    }

    private static String normalizeEmail(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > EMAIL_MAX_LENGTH) {
            throw new InvalidRequestException("email must be at most 255 characters");
        }
        return normalized;
    }

    private ContactPageResponse toPageResponse(Page<Contact> page) {
        List<ContactResponse> content = page.getContent().stream().map(this::toResponse).toList();
        boolean last = (long) page.getNumber() + 1 >= page.getTotalPages();
        return new ContactPageResponse(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                last);
    }

    private static void validatePagination(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidRequestException("page and size produce an offset that is too large");
        }
    }

    private static String normalizeSearch(String search) {
        if (search == null) {
            return null;
        }
        String trimmed = search.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRequestException("search must not be blank");
        }
        if (trimmed.length() > SEARCH_MAX_LENGTH) {
            throw new InvalidRequestException("search must be at most 100 characters");
        }
        return trimmed;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
