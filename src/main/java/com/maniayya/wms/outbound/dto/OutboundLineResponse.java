package com.maniayya.wms.outbound.dto;

import java.util.List;

public record OutboundLineResponse(
        Long id,
        Long productId,
        String sku,
        String productName,
        int orderedQty,
        int allocatedQty,
        int pickedQty,
        List<AllocationResponse> allocations
) {
}
