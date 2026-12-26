package com.contactmanager.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV reader/writer plus the escaping used for the
 * label:value entry columns.
 */
public final class CsvUtils {

    private static final String FORMULA_TRIGGERS = "=+-@\t\r";

    private CsvUtils() {
    }

    public static List<List<String>> parse(String csv) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean afterClosingQuote = false;
        int index = 0;
        int length = csv.length();

        while (index < length) {
            char current = csv.charAt(index);
            if (inQuotes) {
                if (current == '"') {
                    if (index + 1 < length && csv.charAt(index + 1) == '"') {
                        field.append('"');
                        index += 2;
                    } else {
                        inQuotes = false;
                        afterClosingQuote = true;
                        index++;
                    }
                } else {
                    field.append(current);
                    index++;
                }
            } else if (afterClosingQuote) {
                if (current == ',') {
                    row.add(field.toString());
                    field.setLength(0);
                    afterClosingQuote = false;
                    index++;
                } else if (current == '\r' || current == '\n') {
                    row.add(field.toString());
                    field.setLength(0);
                    rows.add(row);
                    row = new ArrayList<>();
                    afterClosingQuote = false;
                    if (current == '\r' && index + 1 < length && csv.charAt(index + 1) == '\n') {
                        index++;
                    }
                    index++;
                } else {
                    throw new IllegalArgumentException(
                            "Malformed CSV: unexpected character after closing quote");
                }
            } else if (current == '"' && field.length() == 0) {
                inQuotes = true;
                index++;
            } else if (current == ',') {
                row.add(field.toString());
                field.setLength(0);
                index++;
            } else if (current == '\r' || current == '\n') {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
                if (current == '\r' && index + 1 < length && csv.charAt(index + 1) == '\n') {
                    index++;
                }
                index++;
            } else {
                field.append(current);
                index++;
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("Malformed CSV: unterminated quoted field");
        }
        if (field.length() > 0 || !row.isEmpty() || afterClosingQuote) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    public static void writeRow(Appendable output, List<String> row) throws IOException {
        for (int i = 0; i < row.size(); i++) {
            if (i > 0) {
                output.append(',');
            }
            output.append(escape(row.get(i)));
        }
        output.append("\r\n");
    }

    public static String write(List<List<String>> rows) {
        StringBuilder output = new StringBuilder();
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) {
                    output.append(',');
                }
                output.append(escape(row.get(i)));
            }
            output.append("\r\n");
        }
        return output.toString();
    }

    public static String escape(String value) {
        String safe = value == null ? "" : value;
        if (safe.indexOf(',') >= 0 || safe.indexOf('"') >= 0
                || safe.indexOf('\r') >= 0 || safe.indexOf('\n') >= 0) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    public static String sanitizeFormula(String value) {
        if (value == null || value.isEmpty()) {
            return value == null ? "" : value;
        }
        char first = value.charAt(0);
        if (first == '\'' || FORMULA_TRIGGERS.indexOf(first) >= 0) {
            return "'" + value;
        }
        return value;
    }

    public static String unguardFormula(String value) {
        if (value == null || value.length() <= 1 || value.charAt(0) != '\'') {
            return value;
        }
        char second = value.charAt(1);
        if (second == '\'' || FORMULA_TRIGGERS.indexOf(second) >= 0) {
            return value.substring(1);
        }
        return value;
    }

    public static String encodeEntries(List<String[]> entries) {
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) {
                output.append(';');
            }
            String[] entry = entries.get(i);
            output.append(escapeEntry(entry[0])).append(':').append(escapeEntry(entry[1]));
        }
        return output.toString();
    }

    public static List<String[]> decodeEntries(String cell) {
        List<String[]> entries = new ArrayList<>();
        if (cell == null || cell.isBlank()) {
            return entries;
        }
        for (String part : splitEscaped(cell, ';')) {
            if (part.isBlank()) {
                continue;
            }
            int separator = indexOfUnescaped(part, ':');
            if (separator < 0) {
                throw new IllegalArgumentException("entries must use label:value format");
            }
            entries.add(new String[]{
                    unescape(part.substring(0, separator)).trim(),
                    unescape(part.substring(separator + 1)).trim()
            });
        }
        return entries;
    }

    private static String escapeEntry(String value) {
        return (value == null ? "" : value)
                .replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(":", "\\:");
    }

    private static List<String> splitEscaped(String value, char separator) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (escaped) {
                current.append(character);
                escaped = false;
            } else if (character == '\\') {
                current.append(character);
                escaped = true;
            } else if (character == separator) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        parts.add(current.toString());
        return parts;
    }

    private static int indexOfUnescaped(String value, char target) {
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (character == '\\') {
                escaped = true;
            } else if (character == target) {
                return i;
            }
        }
        return -1;
    }

    private static String unescape(String value) {
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\\' && i + 1 < value.length()) {
                output.append(value.charAt(++i));
            } else {
                output.append(character);
            }
        }
        return output.toString();
    }
}
