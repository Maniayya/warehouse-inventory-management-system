package com.maniayya.wms.outbound.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OutboundOrderRequest(
        @NotNull Long warehouseId,
        @NotBlank @Size(max = 120) String customerName,
        @Size(max = 255) String shipToAddress,
        @NotEmpty @Valid List<OutboundLineRequest> lines
) {
}
