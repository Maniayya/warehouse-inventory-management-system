package com.maniayya.wms.inbound;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.inbound.dto.InboundOrderRequest;
import com.maniayya.wms.inbound.dto.InboundOrderResponse;
import com.maniayya.wms.inbound.dto.InboundOrderSummary;
import com.maniayya.wms.inbound.dto.PutawayRequest;
import com.maniayya.wms.inbound.dto.ReceiveRequest;
import com.maniayya.wms.inbound.entity.InboundStatus;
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

@Tag(name = "Inbound orders")
@RestController
@RequestMapping("/api/v1/inbound-orders")
@RequiredArgsConstructor
public class InboundOrderController {

    private final InboundOrderService inboundOrderService;

    @GetMapping
    public PageResponse<InboundOrderSummary> search(
            @RequestParam(required = false) InboundStatus status,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String supplier,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return inboundOrderService.search(status, warehouseId, orderNo, supplier, pageable);
    }

    @GetMapping("/{id}")
    public InboundOrderResponse get(@PathVariable Long id) {
        return inboundOrderService.get(id);
    }

    @PostMapping
    public ResponseEntity<InboundOrderResponse> create(@Valid @RequestBody InboundOrderRequest request) {
        InboundOrderResponse created = inboundOrderService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/{id}/receive")
    public InboundOrderResponse receive(@PathVariable Long id, @Valid @RequestBody ReceiveRequest request) {
        return inboundOrderService.receive(id, request);
    }

    @PostMapping("/{id}/putaway")
    public InboundOrderResponse putaway(@PathVariable Long id, @Valid @RequestBody PutawayRequest request) {
        return inboundOrderService.putaway(id, request);
    }
}
