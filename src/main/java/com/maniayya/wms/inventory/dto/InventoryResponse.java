package com.maniayya.wms.inventory.dto;

import java.time.Instant;

public record InventoryResponse(
        Long id,
        Long productId,
        String sku,
        String productName,
        Long warehouseId,
        String warehouseCode,
        Long locationId,
        String locationCode,
        int quantityOnHand,
        int quantityReserved,
        int quantityAvailable,
        Instant createdAt,
        Instant updatedAt
) {
}
