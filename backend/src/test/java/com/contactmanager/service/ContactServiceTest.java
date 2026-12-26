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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
    void rejectsEmailThatExpandsBeyondColumnLimitAfterNormalization() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(owner()));

        String oversized = "\u0130".repeat(64) + "@"
                + "a".repeat(63) + "."
                + "b".repeat(63) + "."
                + "c".repeat(61);

        assertThat(oversized).hasSize(254);

        ContactRequest request = new ContactRequest(
                "Jane", "Doe", null,
                List.of(new ContactEmailDTO("work", oversized)), null);

        assertThatThrownBy(() -> contactService.create(request, 5L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("email must be at most 255 characters");

        verify(contactRepository, never()).save(any(Contact.class));
    }

    @Test
    void updatesOwnContactAndReplacesEmailsAndPhones() {
        Contact existing = contactWithId(10L, "Jane");
        existing.setUser(owner());
        when(contactRepository.findByIdAndUserIdForUpdate(10L, 5L)).thenReturn(Optional.of(existing));
        stubSaveAssigningId();

        ContactRequest request = new ContactRequest(
                "Janet", "Smith", "Director",
                List.of(new ContactEmailDTO("work", "Janet@Work.com")),
                List.of(new ContactPhoneDTO("home", "1234567")));

        ContactResponse response = contactService.update(10L, request, 5L);

        assertThat(response.firstName()).isEqualTo("Janet");
        assertThat(response.lastName()).isEqualTo("Smith");
        assertThat(response.title()).isEqualTo("Director");
        assertThat(response.emails()).extracting(ContactEmailDTO::email)
                .containsExactly("janet@work.com");
        assertThat(response.phones()).extracting(ContactPhoneDTO::phone)
                .containsExactly("1234567");

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(captor.capture());
        Contact saved = captor.getValue();
        assertThat(saved.getUser().getId()).isEqualTo(5L);
        assertThat(saved.getEmails()).hasSize(1);
        assertThat(saved.getEmails().get(0).getContact()).isSameAs(saved);
        assertThat(saved.getPhones()).hasSize(1);
        assertThat(saved.getPhones().get(0).getContact()).isSameAs(saved);
    }

    @Test
    void rejectsUpdateWhenContactIsNotAccessible() {
        when(contactRepository.findByIdAndUserIdForUpdate(99L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.update(
                99L, new ContactRequest("Jane", "Doe", null, null, null), 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Contact not found");

        verify(contactRepository, never()).save(any(Contact.class));
    }

    @Test
    void rejectsUpdateWhenEmailExpandsBeyondColumnLimitAfterNormalization() {
        Contact existing = contactWithId(10L, "Jane");
        existing.setUser(owner());
        when(contactRepository.findByIdAndUserIdForUpdate(10L, 5L)).thenReturn(Optional.of(existing));

        String oversized = "\u0130".repeat(64) + "@"
                + "a".repeat(63) + "."
                + "b".repeat(63) + "."
                + "c".repeat(61);

        ContactRequest request = new ContactRequest(
                "Jane", "Doe", null,
                List.of(new ContactEmailDTO("work", oversized)), null);

        assertThatThrownBy(() -> contactService.update(10L, request, 5L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("email must be at most 255 characters");

        verify(contactRepository, never()).save(any(Contact.class));
    }

    @Test
    void deletesOwnContactAndAssociatedEmailsAndPhones() {
        Contact existing = contactWithId(10L, "Jane");
        existing.setUser(owner());
        when(contactRepository.findByIdAndUserId(10L, 5L)).thenReturn(Optional.of(existing));

        contactService.delete(10L, 5L);

        verify(contactRepository).delete(existing);
    }

    @Test
    void rejectsDeleteWhenContactDoesNotExist() {
        when(contactRepository.findByIdAndUserId(99L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.delete(99L, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Contact not found");

        verify(contactRepository, never()).delete(any(Contact.class));
    }

    @Test
    void rejectsDeleteWhenContactBelongsToAnotherUser() {
        when(contactRepository.findByIdAndUserId(10L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.delete(10L, 5L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(contactRepository, never()).delete(any(Contact.class));
    }

    @Test
    void trimsNamesAndClearsBlankTitleOnCreate() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(owner()));
        stubSaveAssigningId();

        contactService.create(new ContactRequest(" Jane ", " Doe ", "   ", null, null), 5L);

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(captor.capture());
        assertThat(captor.getValue().getFirstName()).isEqualTo("Jane");
        assertThat(captor.getValue().getLastName()).isEqualTo("Doe");
        assertThat(captor.getValue().getTitle()).isNull();
    }

    @Test
    void updateWithEmptyListsRemovesEmailsAndPhones() {
        Contact existing = contactWithId(10L, "Jane");
        existing.setUser(owner());
        when(contactRepository.findByIdAndUserIdForUpdate(10L, 5L)).thenReturn(Optional.of(existing));
        stubSaveAssigningId();

        ContactResponse response = contactService.update(10L,
                new ContactRequest("Jane", "Doe", null, List.of(), List.of()), 5L);

        assertThat(response.emails()).isEmpty();
        assertThat(response.phones()).isEmpty();
        assertThat(existing.getEmails()).isEmpty();
        assertThat(existing.getPhones()).isEmpty();
    }

    @Test
    void searchReturnsEmptyListWhenNoContactsMatch() {
        when(contactRepository.searchByUserId(5L, "Nobody")).thenReturn(List.of());

        List<ContactResponse> results = contactService.getContacts(5L, "Nobody");

        assertThat(results).isEmpty();
    }

    @Test
    void returnsEmptyPageWhenUserHasNoContacts() {
        PageRequest pageable = PageRequest.of(0, 10,
                Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("id")));
        when(contactRepository.findByUserId(5L, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        ContactPageResponse response = contactService.getContacts(5L, null, 0, 10);

        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        assertThat(response.totalPages()).isZero();
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isTrue();
    }

    @Test
    void returnsPageForStreamedExport() {
        PageRequest pageable = PageRequest.of(0, 100,
                Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("id")));
        when(contactRepository.findByUserId(5L, pageable))
                .thenReturn(new PageImpl<>(List.of(contactWithId(10L, "Jane")), pageable, 1));

        ContactPageResponse response = contactService.getContactsPage(5L, 0, 100);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).firstName()).isEqualTo("Jane");
        assertThat(response.last()).isTrue();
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
    void searchesContactsByPartialTermForAuthenticatedUser() {
        when(contactRepository.searchByUserId(5L, "Abdul"))
                .thenReturn(List.of(contactWithId(10L, "Abdul")));

        List<ContactResponse> results = contactService.getContacts(5L, "Abdul");

        assertThat(results).extracting(ContactResponse::firstName).containsExactly("Abdul");
        verify(contactRepository).searchByUserId(5L, "Abdul");
        verify(contactRepository, never()).findAllByUserId(any());
    }

    @Test
    void trimsSearchTermBeforeQuerying() {
        when(contactRepository.searchByUserId(5L, "Abdul")).thenReturn(List.of());

        contactService.getContacts(5L, "  Abdul  ");

        verify(contactRepository).searchByUserId(5L, "Abdul");
    }

    @Test
    void rejectsBlankSearchTerm() {
        assertThatThrownBy(() -> contactService.getContacts(5L, "   "))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("search must not be blank");

        verifyNoInteractions(contactRepository);
    }

    @Test
    void rejectsSearchTermLongerThan100Characters() {
        assertThatThrownBy(() -> contactService.getContacts(5L, "a".repeat(101)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("search must be at most 100 characters");

        verifyNoInteractions(contactRepository);
    }

    @Test
    void nullSearchFallsBackToListingAllContacts() {
        when(contactRepository.findAllByUserId(5L)).thenReturn(List.of());

        contactService.getContacts(5L, null);

        verify(contactRepository).findAllByUserId(5L);
        verify(contactRepository, never()).searchByUserId(any(), any());
    }

    @Test
    void reportsLastPageWithoutOverflowAtMaximumPageNumber() {
        @SuppressWarnings("unchecked")
        Page<Contact> page = mock(Page.class);
        when(page.getContent()).thenReturn(List.of());
        when(page.getNumber()).thenReturn(Integer.MAX_VALUE);
        when(page.getSize()).thenReturn(1);
        when(page.getTotalElements()).thenReturn(1L);
        when(page.getTotalPages()).thenReturn(1);
        when(page.isFirst()).thenReturn(false);
        when(contactRepository.findByUserId(eq(5L), any(PageRequest.class))).thenReturn(page);

        ContactPageResponse response =
                contactService.getContacts(5L, null, Integer.MAX_VALUE, 1);

        assertThat(response.last()).isTrue();
        assertThat(response.totalPages()).isEqualTo(1);
    }

    @Test
    void paginatesOwnContactsWithPageable() {
        PageRequest pageable = PageRequest.of(0, 2,
                Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("id")));
        Page<Contact> page = new PageImpl<>(
                List.of(contactWithId(10L, "Jane"), contactWithId(11L, "John")),
                pageable, 5);
        when(contactRepository.findByUserId(5L, pageable)).thenReturn(page);

        ContactPageResponse response = contactService.getContacts(5L, null, 0, 2);

        assertThat(response.content()).hasSize(2);
        assertThat(response.currentPage()).isZero();
        assertThat(response.pageSize()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isFalse();
        verify(contactRepository).findByUserId(5L, pageable);
        verify(contactRepository, never()).searchPageByUserId(any(), any(), any());
    }

    @Test
    void paginatesSearchResultsForAuthenticatedUser() {
        PageRequest pageable = PageRequest.of(1, 1);
        Page<Contact> page = new PageImpl<>(List.of(contactWithId(10L, "Abdul")), pageable, 2);
        when(contactRepository.searchPageByUserId(5L, "Abdul", pageable)).thenReturn(page);

        ContactPageResponse response = contactService.getContacts(5L, "Abdul", 1, 1);

        assertThat(response.content()).extracting(ContactResponse::firstName)
                .containsExactly("Abdul");
        assertThat(response.currentPage()).isEqualTo(1);
        assertThat(response.totalPages()).isEqualTo(2);
        assertThat(response.first()).isFalse();
        assertThat(response.last()).isTrue();
        verify(contactRepository).searchPageByUserId(5L, "Abdul", pageable);
        verify(contactRepository, never()).findByUserId(any(), any());
    }

    @Test
    void rejectsNegativePageNumber() {
        assertThatThrownBy(() -> contactService.getContacts(5L, null, -1, 10))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("page must be greater than or equal to 0");

        verifyNoInteractions(contactRepository);
    }

    @Test
    void rejectsPageSizeOutsideAllowedRange() {
        assertThatThrownBy(() -> contactService.getContacts(5L, null, 0, 0))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("size must be between 1 and 100");

        assertThatThrownBy(() -> contactService.getContacts(5L, null, 0, 101))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("size must be between 1 and 100");

        verifyNoInteractions(contactRepository);
    }

    @Test
    void rejectsPaginationOffsetBeyondIntegerRange() {
        assertThatThrownBy(() -> contactService.getContacts(5L, null, 1_073_741_824, 2))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("offset that is too large");

        assertThatThrownBy(() -> contactService.getContacts(5L, "Abdul", 1_073_741_824, 2))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("offset that is too large");

        verifyNoInteractions(contactRepository);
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
