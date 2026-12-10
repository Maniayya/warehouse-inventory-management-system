package com.maniayya.wms.outbound.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record OutboundLineRequest(
        @NotNull Long productId,
        @NotNull @Positive Integer orderedQty
) {
}
