package com.maniayya.wms.warehouse.dto;

import com.maniayya.wms.common.Codes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WarehouseRequest(
        @NotBlank @Size(max = 20) @Pattern(regexp = Codes.PATTERN, message = Codes.PATTERN_MESSAGE)
        String code,

        @NotBlank @Size(max = 100)
        String name,

        @Size(max = 255)
        String address,

        Boolean active
) {
    public WarehouseRequest {
        code = Codes.normalize(code);
    }
}
