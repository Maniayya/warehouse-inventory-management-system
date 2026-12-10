package com.maniayya.wms.outbound.dto;

import com.maniayya.wms.outbound.entity.OutboundStatus;

import java.time.Instant;

public record OutboundOrderSummary(
        Long id,
        String orderNo,
        Long warehouseId,
        String warehouseCode,
        String customerName,
        OutboundStatus status,
        Instant shippedAt,
        Instant createdAt
) {
}
