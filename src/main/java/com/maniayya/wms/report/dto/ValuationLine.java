package com.maniayya.wms.report.dto;

import java.math.BigDecimal;

/** @param name a warehouse code or a category */
public record ValuationLine(String name, long units, BigDecimal value) {
}
