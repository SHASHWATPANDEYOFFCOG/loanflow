package com.loanflow.scoring;

import com.loanflow.entity.TransactionDirection;
import com.loanflow.exception.InvalidStatementException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses the LoanFlow statement CSV format: {@code date,description,debit,credit,balance}.
 * Exactly one of debit/credit must hold a positive amount per row. Malformed files are rejected
 * as a whole with row-level messages, never partially imported.
 */
@Component
public class StatementParser {

    public static final List<String> HEADERS = List.of("date", "description", "debit", "credit", "balance");
    private static final int MAX_ROWS = 5000;
    private static final int MAX_REPORTED_ERRORS = 10;
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"));

    public List<ParsedTransaction> parse(InputStream input) {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .setIgnoreHeaderCase(true)
                .setAllowMissingColumnNames(true)
                .get();

        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
             CSVParser parser = format.parse(reader)) {

            validateHeader(parser.getHeaderNames());
            List<ParsedTransaction> rows = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (CSVRecord record : parser) {
                if (rows.size() >= MAX_ROWS) {
                    throw new InvalidStatementException("Statement has more than " + MAX_ROWS + " rows");
                }
                long line = record.getRecordNumber() + 1; // +1 for the header line
                try {
                    rows.add(parseRecord(record));
                } catch (IllegalArgumentException e) {
                    if (errors.size() < MAX_REPORTED_ERRORS) {
                        errors.add("Line " + line + ": " + e.getMessage());
                    }
                }
            }
            if (!errors.isEmpty()) {
                throw new InvalidStatementException("The statement has rows we could not read", errors);
            }
            if (rows.isEmpty()) {
                throw new InvalidStatementException("The statement contains no transactions");
            }
            rows.sort(Comparator.comparing(ParsedTransaction::date));
            return rows;
        } catch (IOException | UncheckedIOException e) {
            throw new InvalidStatementException("The file could not be read as CSV");
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new InvalidStatementException("The file is not a valid CSV statement: " + e.getMessage());
        }
    }

    private void validateHeader(List<String> headerNames) {
        if (headerNames == null || headerNames.isEmpty()) {
            throw new InvalidStatementException("The statement is empty. Expected header: " + String.join(",", HEADERS));
        }
        Set<String> present = new HashSet<>();
        headerNames.forEach(h -> present.add(h.toLowerCase(Locale.ROOT).trim()));
        List<String> missing = HEADERS.stream().filter(h -> !present.contains(h)).toList();
        if (!missing.isEmpty()) {
            throw new InvalidStatementException("Missing column(s): " + String.join(", ", missing)
                    + ". Expected header: " + String.join(",", HEADERS));
        }
    }

    private ParsedTransaction parseRecord(CSVRecord r) {
        if (!r.isConsistent()) {
            throw new IllegalArgumentException("expected 5 columns but found " + r.size());
        }
        LocalDate date = parseDate(r.get("date"));
        String description = r.get("description");
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("description is empty");
        }
        BigDecimal debit = parseAmount(r.get("debit"), "debit", false);
        BigDecimal credit = parseAmount(r.get("credit"), "credit", false);
        BigDecimal balance = parseAmount(r.get("balance"), "balance", true);

        boolean hasDebit = debit != null && debit.signum() > 0;
        boolean hasCredit = credit != null && credit.signum() > 0;
        if (hasDebit == hasCredit) {
            throw new IllegalArgumentException("exactly one of debit or credit must be a positive amount");
        }
        return hasDebit
                ? new ParsedTransaction(date, description.trim(), debit, TransactionDirection.DEBIT, balance)
                : new ParsedTransaction(date, description.trim(), credit, TransactionDirection.CREDIT, balance);
    }

    private LocalDate parseDate(String value) {
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(value.trim(), f);
            } catch (DateTimeParseException ignored) {
                // try the next accepted format
            }
        }
        throw new IllegalArgumentException("invalid date '" + value + "' (use yyyy-MM-dd)");
    }

    private BigDecimal parseAmount(String value, String column, boolean allowNegative) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(value.replace(",", "").trim());
            if (!allowNegative && amount.signum() < 0) {
                throw new IllegalArgumentException(column + " cannot be negative");
            }
            return amount;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid " + column + " amount '" + value + "'");
        }
    }
}
