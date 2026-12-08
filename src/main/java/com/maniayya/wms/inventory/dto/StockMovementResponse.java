package com.maniayya.wms.inventory.dto;

import com.maniayya.wms.inventory.entity.MovementType;

import java.time.Instant;

public record StockMovementResponse(
        Long id,
        Long productId,
        String sku,
        Long fromLocationId,
        String fromLocationCode,
        Long toLocationId,
        String toLocationCode,
        int quantity,
        MovementType type,
        String referenceNo,
        String performedBy,
        Instant createdAt
) {
}
