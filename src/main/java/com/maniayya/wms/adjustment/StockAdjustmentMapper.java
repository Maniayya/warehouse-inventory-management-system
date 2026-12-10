package com.maniayya.wms.adjustment;

import com.maniayya.wms.adjustment.dto.AdjustmentResponse;
import com.maniayya.wms.adjustment.entity.StockAdjustment;
import org.springframework.stereotype.Component;

@Component
public class StockAdjustmentMapper {

    public AdjustmentResponse toResponse(StockAdjustment adjustment) {
        return new AdjustmentResponse(
                adjustment.getId(),
                adjustment.getProduct().getId(),
                adjustment.getProduct().getSku(),
                adjustment.getLocation().getId(),
                adjustment.getLocation().getCode(),
                adjustment.getQuantityChange(),
                adjustment.getReason(),
                adjustment.getStatus(),
                adjustment.getRequestedBy(),
                adjustment.getReviewedBy(),
                adjustment.getReviewedAt(),
                adjustment.getCreatedAt(),
                adjustment.getUpdatedAt());
    }
}
