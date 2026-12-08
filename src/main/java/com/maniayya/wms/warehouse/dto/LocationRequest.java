package com.maniayya.wms.warehouse.dto;

import com.maniayya.wms.common.Codes;
import com.maniayya.wms.warehouse.entity.LocationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The warehouse comes from the URL, so it is not part of the body. */
public record LocationRequest(
        @NotBlank @Size(max = 30) @Pattern(regexp = Codes.PATTERN, message = Codes.PATTERN_MESSAGE)
        String code,

        @NotNull
        LocationType type,

        @Positive
        Integer capacity,

        Boolean active
) {
    public LocationRequest {
        code = Codes.normalize(code);
    }
}
