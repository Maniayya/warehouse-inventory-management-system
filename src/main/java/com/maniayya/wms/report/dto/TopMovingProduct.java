package com.maniayya.wms.report.dto;

public record TopMovingProduct(Long productId, String sku, String name, long unitsPicked, long pickCount) {
}
