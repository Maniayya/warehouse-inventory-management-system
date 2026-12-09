package com.maniayya.wms.inbound.dto;

import com.maniayya.wms.inbound.entity.InboundStatus;

import java.time.Instant;
import java.time.LocalDate;

/** One row of the list. It has no lines, so listing never loads them. */
public record InboundOrderSummary(
        Long id,
        String orderNo,
        Long warehouseId,
        String warehouseCode,
        String supplierName,
        String referenceNo,
        InboundStatus status,
        LocalDate expectedDate,
        Instant createdAt
) {
}
