package com.maniayya.wms.outbound;

import com.maniayya.wms.outbound.dto.AllocationResponse;
import com.maniayya.wms.outbound.dto.OutboundLineResponse;
import com.maniayya.wms.outbound.dto.OutboundOrderResponse;
import com.maniayya.wms.outbound.dto.OutboundOrderSummary;
import com.maniayya.wms.outbound.entity.OutboundAllocation;
import com.maniayya.wms.outbound.entity.OutboundOrder;
import com.maniayya.wms.outbound.entity.OutboundOrderLine;
import org.springframework.stereotype.Component;

@Component
public class OutboundOrderMapper {

    public OutboundOrderResponse toResponse(OutboundOrder order) {
        return new OutboundOrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getWarehouse().getId(),
                order.getWarehouse().getCode(),
                order.getCustomerName(),
                order.getShipToAddress(),
                order.getStatus(),
                order.getShippedAt(),
                order.getCreatedBy(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getLines().stream().map(this::toResponse).toList());
    }

    public OutboundOrderSummary toSummary(OutboundOrder order) {
        return new OutboundOrderSummary(
                order.getId(),
                order.getOrderNo(),
                order.getWarehouse().getId(),
                order.getWarehouse().getCode(),
                order.getCustomerName(),
                order.getStatus(),
                order.getShippedAt(),
                order.getCreatedAt());
    }

    private OutboundLineResponse toResponse(OutboundOrderLine line) {
        return new OutboundLineResponse(
                line.getId(),
                line.getProduct().getId(),
                line.getProduct().getSku(),
                line.getProduct().getName(),
                line.getOrderedQty(),
                line.getAllocatedQty(),
                line.getPickedQty(),
                line.getAllocations().stream().map(this::toResponse).toList());
    }

    private AllocationResponse toResponse(OutboundAllocation allocation) {
        return new AllocationResponse(
                allocation.getInventory().getLocation().getId(),
                allocation.getInventory().getLocation().getCode(),
                allocation.getQuantity());
    }
}
