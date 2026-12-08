package com.maniayya.wms.common;

import org.springframework.data.domain.Page;

import java.util.List;

/** Our own paging JSON, so the API does not depend on Spring's internal Page format. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
