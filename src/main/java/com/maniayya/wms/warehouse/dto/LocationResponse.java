package com.maniayya.wms.warehouse.dto;

import com.maniayya.wms.warehouse.entity.LocationType;

import java.time.Instant;

public record LocationResponse(
        Long id,
        Long warehouseId,
        String code,
        LocationType type,
        Integer capacity,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
