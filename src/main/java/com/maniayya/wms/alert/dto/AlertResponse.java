package com.maniayya.wms.alert.dto;

import com.maniayya.wms.alert.entity.AlertStatus;

import java.time.Instant;

public record AlertResponse(
        Long id,
        Long productId,
        String sku,
        int availableQty,
        int reorderLevel,
        AlertStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt
) {
}
