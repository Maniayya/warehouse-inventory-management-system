package com.maniayya.wms.common;

import java.util.Locale;

public final class Codes {

    /** Letters, digits, hyphen and underscore, for example A-01-03. */
    public static final String PATTERN = "[A-Za-z0-9_-]+";
    public static final String PATTERN_MESSAGE = "may contain only letters, digits, '-' and '_'";

    private Codes() {
    }

    /** Codes and SKUs are stored in UPPERCASE so "abc-1" and "ABC-1" are the same thing. */
    public static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
