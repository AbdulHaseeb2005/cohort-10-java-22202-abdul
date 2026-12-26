package com.contactmanager.service;

import com.contactmanager.dto.ContactEmailDTO;
import com.contactmanager.dto.ContactPageResponse;
import com.contactmanager.dto.ContactPhoneDTO;
import com.contactmanager.dto.ContactRequest;
import com.contactmanager.dto.ContactResponse;
import com.contactmanager.dto.CsvImportResult;
import com.contactmanager.exception.InvalidRequestException;
import com.contactmanager.util.CsvUtils;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ContactCsvService {

    static final long MAX_FILE_SIZE_BYTES = 1_048_576L;
    static final int MAX_ROWS = 1000;
    static final int EXPORT_PAGE_SIZE = 100;
    private static final int MAX_ERRORS = 20;
    private static final List<String> HEADER =
            List.of("firstName", "lastName", "title", "emails", "phones");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "text/csv", "application/csv", "text/plain",
            "application/vnd.ms-excel", "application/octet-stream");

    private static final Logger log = LoggerFactory.getLogger(ContactCsvService.class);

    private final ContactService contactService;
    private final Validator validator;

    public ContactCsvService(ContactService contactService, Validator validator) {
        this.contactService = contactService;
        this.validator = validator;
    }

    public void exportContacts(Long userId, OutputStream output) throws IOException {
        Writer writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        CsvUtils.writeRow(writer, HEADER);

        long exported = 0;
        int page = 0;
        boolean last;
        do {
            ContactPageResponse pageResponse =
                    contactService.getContactsPage(userId, page, EXPORT_PAGE_SIZE);
            for (ContactResponse contact : pageResponse.content()) {
                CsvUtils.writeRow(writer, toRow(contact));
                exported++;
            }
            writer.flush();
            last = pageResponse.last();
            page++;
        } while (!last);

        log.info("Exported {} contacts for userId={}", exported, userId);
    }

    private static List<String> toRow(ContactResponse contact) {
        return List.of(
                CsvUtils.sanitizeFormula(contact.firstName()),
                CsvUtils.sanitizeFormula(contact.lastName()),
                CsvUtils.sanitizeFormula(contact.title() == null ? "" : contact.title()),
                CsvUtils.sanitizeFormula(CsvUtils.encodeEntries(emailEntries(contact.emails()))),
                CsvUtils.sanitizeFormula(CsvUtils.encodeEntries(phoneEntries(contact.phones()))));
    }

    public CsvImportResult importContacts(MultipartFile file, Long userId) {
        validateFile(file);

        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(file.getBytes()))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw new InvalidRequestException("CSV file must be valid UTF-8");
        } catch (IOException exception) {
            throw new InvalidRequestException("CSV file could not be read");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }

        List<List<String>> rows;
        try {
            rows = CsvUtils.parse(content);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(exception.getMessage());
        }
        if (rows.isEmpty()) {
            throw new InvalidRequestException("CSV file is empty");
        }
        validateHeader(rows.get(0));
        if (rows.size() - 1 > MAX_ROWS) {
            throw new InvalidRequestException("CSV file must contain at most " + MAX_ROWS + " contacts");
        }

        int imported = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }
            try {
                ContactRequest request = toRequest(row);
                Set<ConstraintViolation<ContactRequest>> violations = validator.validate(request);
                if (!violations.isEmpty()) {
                    throw new IllegalArgumentException(violations.iterator().next().getMessage());
                }
                contactService.create(request, userId);
                imported++;
            } catch (DataIntegrityViolationException exception) {
                failed++;
                log.warn("CSV import row {} skipped due to a data conflict", i + 1);
                if (errors.size() < MAX_ERRORS) {
                    errors.add("Row " + (i + 1)
                            + ": The contact could not be saved because of a data conflict");
                }
            } catch (IllegalArgumentException | InvalidRequestException exception) {
                failed++;
                if (errors.size() < MAX_ERRORS) {
                    errors.add("Row " + (i + 1) + ": " + exception.getMessage());
                }
            }
        }

        log.info("CSV import completed for userId={} imported={} failed={}", userId, imported, failed);
        return new CsvImportResult(imported, failed, errors);
    }

    private static void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            log.warn("CSV import rejected: empty file");
            throw new InvalidRequestException("CSV file is required and must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            log.warn("CSV import rejected: file exceeds the size limit");
            throw new InvalidRequestException("CSV file must be at most 1 MB");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            log.warn("CSV import rejected: missing .csv filename");
            throw new InvalidRequestException("Uploaded file must have a .csv extension");
        }
        String contentType = file.getContentType();
        if (contentType != null) {
            String baseType = contentType.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
            if (!ALLOWED_CONTENT_TYPES.contains(baseType)) {
                log.warn("CSV import rejected: unsupported content type");
                throw new InvalidRequestException("Unsupported file type; upload a CSV file");
            }
        }
    }

    private static void validateHeader(List<String> header) {
        boolean valid = header.size() == HEADER.size();
        if (valid) {
            for (int i = 0; i < HEADER.size(); i++) {
                if (!HEADER.get(i).equalsIgnoreCase(header.get(i).trim())) {
                    valid = false;
                    break;
                }
            }
        }
        if (!valid) {
            throw new InvalidRequestException(
                    "CSV header must be: " + String.join(",", HEADER));
        }
    }

    private static ContactRequest toRequest(List<String> row) {
        if (row.size() != HEADER.size()) {
            throw new IllegalArgumentException("expected 5 columns");
        }
        String firstName = CsvUtils.unguardFormula(row.get(0)).trim();
        String lastName = CsvUtils.unguardFormula(row.get(1)).trim();
        String title = CsvUtils.unguardFormula(row.get(2)).trim();

        List<ContactEmailDTO> emails = CsvUtils
                .decodeEntries(CsvUtils.unguardFormula(row.get(3))).stream()
                .map(entry -> new ContactEmailDTO(entry[0], entry[1]))
                .toList();
        List<ContactPhoneDTO> phones = CsvUtils
                .decodeEntries(CsvUtils.unguardFormula(row.get(4))).stream()
                .map(entry -> new ContactPhoneDTO(entry[0], entry[1]))
                .toList();

        return new ContactRequest(firstName, lastName, title.isEmpty() ? null : title, emails, phones);
    }

    private static List<String[]> emailEntries(List<ContactEmailDTO> emails) {
        return emails.stream()
                .map(email -> new String[]{email.label(), email.email()})
                .toList();
    }

    private static List<String[]> phoneEntries(List<ContactPhoneDTO> phones) {
        return phones.stream()
                .map(phone -> new String[]{phone.label(), phone.phone()})
                .toList();
    }
}
