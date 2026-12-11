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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock
    private ContactRepository contactRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ContactService contactService;

    private static User owner() {
        User user = new User();
        user.setId(5L);
        user.setFirstName("Owner");
        user.setLastName("User");
        user.setEmail("owner@example.com");
        user.setPasswordHash("$2a$10$hashed");
        return user;
    }

    private static Contact contactWithId(long id, String firstName) {
        Contact contact = new Contact();
        contact.setId(id);
        contact.setFirstName(firstName);
        contact.setLastName("Doe");
        contact.setTitle("Manager");
        contact.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));

        ContactEmail work = new ContactEmail();
        work.setLabel("work");
        work.setEmail("jane@work.com");
        contact.addEmail(work);

        ContactEmail home = new ContactEmail();
        home.setLabel("home");
        home.setEmail("jane@home.com");
        contact.addEmail(home);

        ContactPhone mobile = new ContactPhone();
        mobile.setLabel("mobile");
        mobile.setPhone("9876543210");
        contact.addPhone(mobile);

        return contact;
    }

    private void stubSaveAssigningId() {
        when(contactRepository.save(any(Contact.class))).thenAnswer(invocation -> {
            Contact contact = invocation.getArgument(0);
            contact.setId(10L);
            contact.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
            return contact;
        });
    }

    @Test
    void createsContactWithEmailsAndPhonesOwnedByAuthenticatedUser() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(owner()));
        stubSaveAssigningId();

        ContactRequest request = new ContactRequest(
                "Jane", "Doe", "Manager",
                List.of(new ContactEmailDTO("work", "Jane@Work.com"),
                        new ContactEmailDTO("home", "jane@home.com")),
                List.of(new ContactPhoneDTO("mobile", "9876543210")));

        ContactResponse response = contactService.create(request, 5L);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.title()).isEqualTo("Manager");
        assertThat(response.emails()).hasSize(2);
        assertThat(response.emails().get(0).email()).isEqualTo("jane@work.com");
        assertThat(response.phones()).hasSize(1);

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(captor.capture());
        Contact saved = captor.getValue();
        assertThat(saved.getUser().getId()).isEqualTo(5L);
        assertThat(saved.getEmails()).hasSize(2);
        assertThat(saved.getPhones()).hasSize(1);
        assertThat(saved.getEmails()).allMatch(email -> email.getContact() == saved);
        assertThat(saved.getPhones()).allMatch(phone -> phone.getContact() == saved);
    }

    @Test
    void createsContactWithoutEmailOrPhoneLists() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(owner()));
        stubSaveAssigningId();

        ContactResponse response = contactService.create(
                new ContactRequest("Jane", "Doe", null, null, null), 5L);

        assertThat(response.emails()).isEmpty();
        assertThat(response.phones()).isEmpty();
        verify(contactRepository).save(any(Contact.class));
    }

    @Test
    void rejectsCreationWhenAuthenticatedUserDoesNotExist() {
        when(userRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.create(
                new ContactRequest("Jane", "Doe", null, null, null), 5L))
                .isInstanceOf(UsernameNotFoundException.class);

        verify(contactRepository, never()).save(any(Contact.class));
    }

    @Test
    void retrievesExistingContactWithEmailsAndPhones() {
        when(contactRepository.findByIdAndUserId(10L, 5L)).thenReturn(Optional.of(contactWithId(10L, "Jane")));

        ContactResponse response = contactService.getContact(10L, 5L);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.emails()).hasSize(2);
        assertThat(response.emails()).extracting(ContactEmailDTO::label)
                .containsExactly("work", "home");
        assertThat(response.phones()).hasSize(1);
        assertThat(response.phones().get(0).phone()).isEqualTo("9876543210");
        verify(contactRepository).findByIdAndUserId(10L, 5L);
    }

    @Test
    void retrievesOnlyCurrentUsersContacts() {
        when(contactRepository.findAllByUserId(5L)).thenReturn(List.of(
                contactWithId(10L, "Jane"),
                contactWithId(11L, "John")));

        List<ContactResponse> contacts = contactService.getContacts(5L);

        assertThat(contacts).hasSize(2);
        assertThat(contacts).extracting(ContactResponse::firstName)
                .containsExactly("Jane", "John");
        verify(contactRepository).findAllByUserId(5L);
    }

    @Test
    void throwsWhenContactDoesNotExist() {
        when(contactRepository.findByIdAndUserId(99L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.getContact(99L, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Contact not found");
    }

    @Test
    void throwsWhenContactBelongsToAnotherUser() {
        when(contactRepository.findByIdAndUserId(10L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.getContact(10L, 5L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(contactRepository).findByIdAndUserId(10L, 5L);
    }
}
