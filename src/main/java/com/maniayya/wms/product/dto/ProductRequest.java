package com.maniayya.wms.product.dto;

import com.maniayya.wms.common.Codes;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Body of POST and PUT /products. "active" may be left out. */
public record ProductRequest(
        @NotBlank @Size(max = 50) @Pattern(regexp = Codes.PATTERN, message = Codes.PATTERN_MESSAGE)
        String sku,

        @NotBlank @Size(max = 150)
        String name,

        @Size(max = 2000)
        String description,

        @Size(max = 60)
        String category,

        @NotBlank @Size(max = 20)
        String unitOfMeasure,

        @NotNull @PositiveOrZero
        Integer reorderLevel,

        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2)
        BigDecimal unitPrice,

        Boolean active
) {
    public ProductRequest {
        sku = Codes.normalize(sku);
    }
}
