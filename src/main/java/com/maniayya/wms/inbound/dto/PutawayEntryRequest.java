package com.maniayya.wms.inbound.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PutawayEntryRequest(
        @NotNull Long lineId,
        @NotNull Long locationId,
        @NotNull @Positive Integer quantity
) {
}
