package com.maniayya.wms.inbound.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** One line may be split over several storage locations by listing it more than once. */
public record PutawayRequest(
        @NotEmpty @Valid List<PutawayEntryRequest> entries
) {
}
