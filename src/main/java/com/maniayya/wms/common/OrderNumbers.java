package com.maniayya.wms.common;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public final class OrderNumbers {

    private OrderNumbers() {
    }

    /** For example IB-20261209-4F7K2A. The unique constraint in the database is the safety net. */
    public static String generate(String prefix) {
        String date = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE);
        String random = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return prefix + "-" + date + "-" + random;
    }
}
