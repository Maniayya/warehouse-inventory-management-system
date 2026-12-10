package com.maniayya.wms.report.dto;

/** @param shortage how many units are missing to reach the reorder level */
public record LowStockItem(
        Long productId,
        String sku,
        String name,
        String category,
        int reorderLevel,
        int onHand,
        int reserved,
        int available,
        int shortage
) {
}
