package com.maniayya.wms.outbound.dto;

/** One stop on the pick list: take this many from this location. */
public record AllocationResponse(
        Long locationId,
        String locationCode,
        int quantity
) {
}
