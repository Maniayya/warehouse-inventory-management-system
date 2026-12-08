package com.maniayya.wms.inventory;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.inventory.dto.InventoryResponse;
import com.maniayya.wms.inventory.dto.StockMovementResponse;
import com.maniayya.wms.inventory.dto.TransferRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Inventory")
@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    public PageResponse<InventoryResponse> search(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long locationId,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return inventoryService.search(productId, warehouseId, locationId, pageable);
    }

    @PostMapping("/transfer")
    public StockMovementResponse transfer(@Valid @RequestBody TransferRequest request) {
        return inventoryService.transfer(request);
    }
}
