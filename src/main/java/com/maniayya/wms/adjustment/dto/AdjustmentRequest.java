package com.maniayya.wms.adjustment.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdjustmentRequest(
        @NotNull Long productId,
        @NotNull Long locationId,
        /* positive = add stock, negative = remove stock, 0 is rejected by the service */
        @NotNull @Min(-1_000_000) @Max(1_000_000) Integer quantityChange,
        @NotBlank @Size(max = 255) String reason
) {
}
