package com.maniayya.wms.inbound.dto;

import com.maniayya.wms.inbound.entity.InboundStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record InboundOrderResponse(
        Long id,
        String orderNo,
        Long warehouseId,
        String warehouseCode,
        String supplierName,
        String referenceNo,
        InboundStatus status,
        LocalDate expectedDate,
        Long receivingLocationId,
        String receivingLocationCode,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<InboundLineResponse> lines
) {
}
