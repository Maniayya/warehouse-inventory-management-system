package com.maniayya.wms.product.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String sku,
        String name,
        String description,
        String category,
        String unitOfMeasure,
        int reorderLevel,
        BigDecimal unitPrice,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
