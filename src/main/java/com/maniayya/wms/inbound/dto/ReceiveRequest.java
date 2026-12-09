package com.maniayya.wms.inbound.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * "lines" is optional. Leave it out to receive every line in full.
 * If given, a line that is not listed receives 0.
 */
public record ReceiveRequest(
        @NotNull Long locationId,
        @Valid List<ReceiveLineRequest> lines
) {
}
