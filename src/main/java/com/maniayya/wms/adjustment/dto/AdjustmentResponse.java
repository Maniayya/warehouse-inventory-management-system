package com.maniayya.wms.adjustment.dto;

import com.maniayya.wms.adjustment.entity.AdjustmentStatus;

import java.time.Instant;

public record AdjustmentResponse(
        Long id,
        Long productId,
        String sku,
        Long locationId,
        String locationCode,
        int quantityChange,
        String reason,
        AdjustmentStatus status,
        String requestedBy,
        String reviewedBy,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
