package com.contactmanager.controller;

import com.contactmanager.dto.ContactEmailDTO;
import com.contactmanager.dto.ContactPhoneDTO;
import com.contactmanager.dto.ContactResponse;
import com.contactmanager.exception.GlobalExceptionHandler;
import com.contactmanager.exception.ResourceNotFoundException;
import com.contactmanager.service.ContactService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.security.Principal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ContactController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ContactControllerTest {

    private static final String VALID_REQUEST = """
            {
              "firstName": "Jane",
              "lastName": "Doe",
              "title": "Manager",
              "emails": [
                {"label": "work", "email": "jane@work.com"},
                {"label": "home", "email": "jane@home.com"}
              ],
              "phones": [
                {"label": "mobile", "phone": "9876543210"}
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ContactService contactService;

    private static ContactResponse sampleResponse() {
        return new ContactResponse(
                10L, "Jane", "Doe", "Manager",
                List.of(new ContactEmailDTO("work", "jane@work.com"),
                        new ContactEmailDTO("home", "jane@home.com")),
                List.of(new ContactPhoneDTO("mobile", "9876543210")),
                Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static Principal principal() {
        return () -> "5";
    }

    private static MockHttpServletRequestBuilder authorizedPost(String body) {
        return post("/api/contacts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .principal(principal());
    }

    @Test
    void createContactReturns201WithSavedContact() throws Exception {
        when(contactService.create(any(), eq(5L))).thenReturn(sampleResponse());

        mockMvc.perform(authorizedPost(VALID_REQUEST))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.title").value("Manager"))
                .andExpect(jsonPath("$.emails.length()").value(2))
                .andExpect(jsonPath("$.emails[0].label").value("work"))
                .andExpect(jsonPath("$.phones.length()").value(1));

        verify(contactService).create(any(), eq(5L));
    }

    @Test
    void ownershipComesFromAuthenticatedUserNotPayload() throws Exception {
        when(contactService.create(any(), eq(5L))).thenReturn(sampleResponse());
        String bodyWithForgedOwner = VALID_REQUEST.replaceFirst("\\{",
                "{\n  \"userId\": 999,\n  \"ownerId\": 999,");

        mockMvc.perform(authorizedPost(bodyWithForgedOwner))
                .andExpect(status().isCreated());

        verify(contactService).create(any(), eq(5L));
    }

    @Test
    void missingRequiredFieldsReturns400() throws Exception {
        String body = """
                {
                  "firstName": "",
                  "lastName": "Doe",
                  "emails": []
                }
                """;

        mockMvc.perform(authorizedPost(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(contactService);
    }

    @Test
    void invalidNestedEmailReturns400() throws Exception {
        String body = """
                {
                  "firstName": "Jane",
                  "lastName": "Doe",
                  "emails": [
                    {"label": "", "email": "not-an-email"}
                  ]
                }
                """;

        mockMvc.perform(authorizedPost(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(contactService);
    }

    @Test
    void listContactsReturnsCurrentUsersContacts() throws Exception {
        when(contactService.getContacts(5L)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(get("/api/contacts").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].emails.length()").value(2))
                .andExpect(jsonPath("$[0].phones.length()").value(1));

        verify(contactService).getContacts(5L);
    }

    @Test
    void getContactReturnsContactDetails() throws Exception {
        when(contactService.getContact(10L, 5L)).thenReturn(sampleResponse());

        mockMvc.perform(get("/api/contacts/10").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.emails[1].label").value("home"))
                .andExpect(jsonPath("$.phones[0].label").value("mobile"));

        verify(contactService).getContact(10L, 5L);
    }

    @Test
    void getMissingContactReturns404() throws Exception {
        when(contactService.getContact(99L, 5L))
                .thenThrow(new ResourceNotFoundException("Contact not found"));

        mockMvc.perform(get("/api/contacts/99").principal(principal()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Contact not found"));
    }

    @Test
    void getAnotherUsersContactReturns404() throws Exception {
        when(contactService.getContact(10L, 5L))
                .thenThrow(new ResourceNotFoundException("Contact not found"));

        mockMvc.perform(get("/api/contacts/10").principal(principal()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
