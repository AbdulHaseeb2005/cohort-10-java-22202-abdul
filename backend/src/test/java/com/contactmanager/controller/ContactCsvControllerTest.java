package com.contactmanager.controller;

import com.contactmanager.dto.CsvImportResult;
import com.contactmanager.exception.GlobalExceptionHandler;
import com.contactmanager.exception.InvalidRequestException;
import com.contactmanager.service.ContactCsvService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ContactCsvController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ContactCsvControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ContactCsvService contactCsvService;

    private static Principal principal() {
        return () -> "5";
    }

    private static MockMultipartFile csvFile() {
        return new MockMultipartFile("file", "contacts.csv", "text/csv",
                "firstName,lastName,title,emails,phones\r\nJane,Doe,,,\r\n"
                        .getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void exportReturnsCsvAttachment() throws Exception {
        doAnswer(invocation -> {
            OutputStream output = invocation.getArgument(1);
            output.write("firstName,lastName\r\nJane,Doe\r\n".getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(contactCsvService).exportContacts(eq(5L), any(OutputStream.class));

        mockMvc.perform(get("/api/contacts/export").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(content().string("firstName,lastName\r\nJane,Doe\r\n"));

        verify(contactCsvService).exportContacts(eq(5L), any(OutputStream.class));
    }

    @Test
    void failedExportWithCsvAcceptReturnsJsonError() throws Exception {
        doThrow(new InvalidRequestException("Export failed"))
                .when(contactCsvService).exportContacts(eq(5L), any(OutputStream.class));

        mockMvc.perform(get("/api/contacts/export")
                        .accept("text/csv")
                        .principal(principal()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Export failed"))
                .andExpect(jsonPath("$.path").value("/api/contacts/export"));

        verify(contactCsvService).exportContacts(eq(5L), any(OutputStream.class));
    }

    @Test
    void midExportFailureReturnsJsonErrorWithoutPartialCsv() throws Exception {
        doAnswer(invocation -> {
            OutputStream output = invocation.getArgument(1);
            output.write("firstName,lastName\r\nJane,Doe\r\n".getBytes(StandardCharsets.UTF_8));
            throw new IllegalStateException("database unavailable");
        }).when(contactCsvService).exportContacts(eq(5L), any(OutputStream.class));

        mockMvc.perform(get("/api/contacts/export").principal(principal()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Jane,Doe"))));
    }

    @Test
    void importReturnsSuccessAndFailureCounts() throws Exception {
        when(contactCsvService.importContacts(any(), eq(5L)))
                .thenReturn(new CsvImportResult(2, 1, List.of("Row 3: email must be a valid address")));

        mockMvc.perform(multipart("/api/contacts/import")
                        .file(csvFile())
                        .principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.errors[0]").value("Row 3: email must be a valid address"));

        verify(contactCsvService).importContacts(any(), eq(5L));
    }

    @Test
    void invalidFileReturns400() throws Exception {
        when(contactCsvService.importContacts(any(), eq(5L)))
                .thenThrow(new InvalidRequestException("Unsupported file type; upload a CSV file"));

        mockMvc.perform(multipart("/api/contacts/import")
                        .file(csvFile())
                        .principal(principal()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Unsupported file type; upload a CSV file"));
    }
}
