package com.maniayya.wms.inbound.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record InboundLineRequest(
        @NotNull Long productId,
        @NotNull @Positive Integer expectedQty
) {
}
