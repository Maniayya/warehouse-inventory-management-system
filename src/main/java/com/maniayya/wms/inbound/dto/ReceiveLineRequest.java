package com.maniayya.wms.inbound.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ReceiveLineRequest(
        @NotNull Long lineId,
        @NotNull @PositiveOrZero Integer quantity
) {
}
