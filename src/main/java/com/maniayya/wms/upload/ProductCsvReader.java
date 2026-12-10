package com.maniayya.wms.upload;

import com.maniayya.wms.product.dto.ProductRequest;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns CSV bytes into rows. It only reads and converts types; whether a value is acceptable
 * is decided later by the same validation rules the REST API uses.
 *
 * Header (any order, any letter case):
 * sku,name,unitOfMeasure,reorderLevel,unitPrice[,description,category,active]
 */
@Component
public class ProductCsvReader {

    static final int MAX_ROWS = 5000;

    private static final List<String> REQUIRED = List.of("sku", "name", "unitOfMeasure", "reorderLevel", "unitPrice");

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()                 // take column names from the first line
            .setSkipHeaderRecord(true)
            .setIgnoreHeaderCase(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .get();

    public List<CsvRow> read(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) {
            text = text.substring(1);    // Excel puts an invisible marker at the start of "CSV UTF-8" files
        }
        try (CSVParser parser = CSVParser.parse(new StringReader(text), FORMAT)) {
            requireColumns(parser);
            List<CsvRow> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                if (rows.size() == MAX_ROWS) {
                    throw new CsvFileException("The file has more than " + MAX_ROWS + " rows; split it");
                }
                rows.add(toRow(record));
            }
            if (rows.isEmpty()) {
                throw new CsvFileException("The file has no data rows");
            }
            return rows;
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            // broken quoting, duplicate column names and the like
            throw new CsvFileException("The file is not a valid CSV: " + e.getMessage());
        }
    }

    private void requireColumns(CSVParser parser) {
        // the header map ignores letter case, so containsKey does too
        List<String> missing = REQUIRED.stream()
                .filter(column -> !parser.getHeaderMap().containsKey(column))
                .toList();
        if (!missing.isEmpty()) {
            throw new CsvFileException("Missing column(s): " + String.join(", ", missing));
        }
    }

    private CsvRow toRow(CSVRecord record) {
        long rowNumber = record.getRecordNumber() + 1;
        try {
            ProductRequest product = new ProductRequest(
                    value(record, "sku"),
                    value(record, "name"),
                    value(record, "description"),
                    value(record, "category"),
                    value(record, "unitOfMeasure"),
                    wholeNumber(value(record, "reorderLevel")),
                    decimal(value(record, "unitPrice")),
                    trueOrFalse(value(record, "active")));
            return new CsvRow(rowNumber, product, null);
        } catch (IllegalArgumentException e) {
            return new CsvRow(rowNumber, null, e.getMessage());
        }
    }

    /** Null when the column is absent, the row is short, or the cell is blank. */
    private String value(CSVRecord record, String column) {
        if (!record.isMapped(column) || !record.isSet(column)) {
            return null;
        }
        String value = record.get(column);
        return value.isBlank() ? null : value;
    }

    private Integer wholeNumber(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("reorderLevel: not a whole number: " + value);
        }
    }

    private BigDecimal decimal(String value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("unitPrice: not a number: " + value);
        }
    }

    private Boolean trueOrFalse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            default -> throw new IllegalArgumentException("active: must be true or false: " + value);
        };
    }
}
