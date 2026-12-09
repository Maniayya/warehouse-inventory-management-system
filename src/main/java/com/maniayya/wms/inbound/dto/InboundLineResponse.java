package com.maniayya.wms.inbound.dto;

public record InboundLineResponse(
        Long id,
        Long productId,
        String sku,
        String productName,
        int expectedQty,
        int receivedQty,
        int putawayQty
) {
}
