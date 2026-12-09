package com.maniayya.wms.inbound;

import com.maniayya.wms.inbound.dto.InboundLineResponse;
import com.maniayya.wms.inbound.dto.InboundOrderResponse;
import com.maniayya.wms.inbound.dto.InboundOrderSummary;
import com.maniayya.wms.inbound.entity.InboundOrder;
import com.maniayya.wms.inbound.entity.InboundOrderLine;
import com.maniayya.wms.warehouse.entity.Location;
import org.springframework.stereotype.Component;

@Component
public class InboundOrderMapper {

    public InboundOrderResponse toResponse(InboundOrder order) {
        Location receiving = order.getReceivingLocation();
        return new InboundOrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getWarehouse().getId(),
                order.getWarehouse().getCode(),
                order.getSupplierName(),
                order.getReferenceNo(),
                order.getStatus(),
                order.getExpectedDate(),
                receiving == null ? null : receiving.getId(),
                receiving == null ? null : receiving.getCode(),
                order.getCreatedBy(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getLines().stream().map(this::toResponse).toList());
    }

    public InboundOrderSummary toSummary(InboundOrder order) {
        return new InboundOrderSummary(
                order.getId(),
                order.getOrderNo(),
                order.getWarehouse().getId(),
                order.getWarehouse().getCode(),
                order.getSupplierName(),
                order.getReferenceNo(),
                order.getStatus(),
                order.getExpectedDate(),
                order.getCreatedAt());
    }

    private InboundLineResponse toResponse(InboundOrderLine line) {
        return new InboundLineResponse(
                line.getId(),
                line.getProduct().getId(),
                line.getProduct().getSku(),
                line.getProduct().getName(),
                line.getExpectedQty(),
                line.getReceivedQty(),
                line.getPutawayQty());
    }
}
