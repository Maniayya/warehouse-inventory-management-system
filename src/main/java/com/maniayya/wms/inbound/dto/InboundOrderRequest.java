package com.maniayya.wms.inbound.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record InboundOrderRequest(
        @NotNull Long warehouseId,
        @NotBlank @Size(max = 120) String supplierName,
        @Size(max = 50) String referenceNo,
        LocalDate expectedDate,
        @NotEmpty @Valid List<InboundLineRequest> lines
) {
}
