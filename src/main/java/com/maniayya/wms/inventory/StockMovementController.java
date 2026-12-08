package com.maniayya.wms.inventory;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.inventory.dto.StockMovementResponse;
import com.maniayya.wms.inventory.entity.MovementType;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Read-only: movements are created by stock operations, never by a client. */
@Tag(name = "Stock movements")
@RestController
@RequestMapping("/api/v1/stock-movements")
@RequiredArgsConstructor
public class StockMovementController {

    private final StockMovementService stockMovementService;

    @GetMapping
    public PageResponse<StockMovementResponse> search(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) MovementType type,
            @RequestParam(required = false) Instant from,   // e.g. 2026-12-01T00:00:00Z
            @RequestParam(required = false) Instant to,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return stockMovementService.search(productId, type, from, to, pageable);
    }
}
