package com.maniayya.wms.inventory.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TransferRequest(
        @NotNull Long productId,
        @NotNull Long fromLocationId,
        @NotNull Long toLocationId,
        @NotNull @Positive Integer quantity,
        @Size(max = 50) String referenceNo
) {
}
