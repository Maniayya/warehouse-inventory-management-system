package com.maniayya.wms.common;

import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

/**
 * Small building blocks for optional search filters.
 * A filter whose value is missing adds no condition to the query.
 */
public final class Filters {

    private static final char ESCAPE = '\\';

    private Filters() {
    }

    /** Case-insensitive "field contains value". */
    public static <T> Specification<T> contains(String field, String value) {
        if (value == null || value.isBlank()) {
            return Specification.unrestricted();
        }
        String pattern = "%" + escapeLike(value.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, builder) -> builder.like(builder.lower(root.get(field)), pattern, ESCAPE);
    }

    /** Exact match. */
    public static <T> Specification<T> equalTo(String field, Object value) {
        if (value == null) {
            return Specification.unrestricted();
        }
        return (root, query, builder) -> builder.equal(root.get(field), value);
    }

    /** Stops % and _ typed by a user from acting as wildcards. */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
