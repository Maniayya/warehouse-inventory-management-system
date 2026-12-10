package com.maniayya.wms.adjustment;

import com.maniayya.wms.adjustment.dto.AdjustmentRequest;
import com.maniayya.wms.adjustment.dto.AdjustmentResponse;
import com.maniayya.wms.adjustment.entity.AdjustmentStatus;
import com.maniayya.wms.common.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Stock adjustments")
@RestController
@RequestMapping("/api/v1/adjustments")
@RequiredArgsConstructor
public class StockAdjustmentController {

    private final StockAdjustmentService adjustmentService;

    @GetMapping
    public PageResponse<AdjustmentResponse> search(
            @RequestParam(required = false) AdjustmentStatus status,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long locationId,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adjustmentService.search(status, productId, locationId, pageable);
    }

    @GetMapping("/{id}")
    public AdjustmentResponse get(@PathVariable Long id) {
        return adjustmentService.get(id);
    }

    @PostMapping
    public ResponseEntity<AdjustmentResponse> request(@Valid @RequestBody AdjustmentRequest request) {
        AdjustmentResponse created = adjustmentService.request(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/{id}/approve")
    public AdjustmentResponse approve(@PathVariable Long id) {
        return adjustmentService.approve(id);
    }

    @PostMapping("/{id}/reject")
    public AdjustmentResponse reject(@PathVariable Long id) {
        return adjustmentService.reject(id);
    }
}
