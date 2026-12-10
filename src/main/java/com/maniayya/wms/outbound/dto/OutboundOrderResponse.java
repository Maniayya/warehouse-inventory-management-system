package com.maniayya.wms.outbound.dto;

import com.maniayya.wms.outbound.entity.OutboundStatus;

import java.time.Instant;
import java.util.List;

public record OutboundOrderResponse(
        Long id,
        String orderNo,
        Long warehouseId,
        String warehouseCode,
        String customerName,
        String shipToAddress,
        OutboundStatus status,
        Instant shippedAt,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<OutboundLineResponse> lines
) {
}
