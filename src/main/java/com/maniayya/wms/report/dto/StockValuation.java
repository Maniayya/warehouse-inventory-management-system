package com.maniayya.wms.report.dto;

import java.math.BigDecimal;
import java.util.List;

/** What the stock on hand is worth, at the product's unit price. */
public record StockValuation(
        long totalUnits,
        BigDecimal totalValue,
        List<ValuationLine> byWarehouse,
        List<ValuationLine> byCategory
) {
}
