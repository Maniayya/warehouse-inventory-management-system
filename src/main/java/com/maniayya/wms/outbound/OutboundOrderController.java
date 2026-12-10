package com.maniayya.wms.outbound;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.outbound.dto.OutboundOrderRequest;
import com.maniayya.wms.outbound.dto.OutboundOrderResponse;
import com.maniayya.wms.outbound.dto.OutboundOrderSummary;
import com.maniayya.wms.outbound.entity.OutboundStatus;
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

@Tag(name = "Outbound orders")
@RestController
@RequestMapping("/api/v1/outbound-orders")
@RequiredArgsConstructor
public class OutboundOrderController {

    private final OutboundOrderService outboundOrderService;

    @GetMapping
    public PageResponse<OutboundOrderSummary> search(
            @RequestParam(required = false) OutboundStatus status,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String customer,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return outboundOrderService.search(status, warehouseId, orderNo, customer, pageable);
    }

    @GetMapping("/{id}")
    public OutboundOrderResponse get(@PathVariable Long id) {
        return outboundOrderService.get(id);
    }

    @PostMapping
    public ResponseEntity<OutboundOrderResponse> create(@Valid @RequestBody OutboundOrderRequest request) {
        OutboundOrderResponse created = outboundOrderService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/{id}/allocate")
    public OutboundOrderResponse allocate(@PathVariable Long id) {
        return outboundOrderService.allocate(id);
    }

    @PostMapping("/{id}/pick")
    public OutboundOrderResponse pick(@PathVariable Long id) {
        return outboundOrderService.pick(id);
    }

    @PostMapping("/{id}/ship")
    public OutboundOrderResponse ship(@PathVariable Long id) {
        return outboundOrderService.ship(id);
    }

    @PostMapping("/{id}/cancel")
    public OutboundOrderResponse cancel(@PathVariable Long id) {
        return outboundOrderService.cancel(id);
    }
}
