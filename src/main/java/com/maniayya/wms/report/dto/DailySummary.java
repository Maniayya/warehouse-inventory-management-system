package com.maniayya.wms.report.dto;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * @param netAdjustment units added minus units removed by adjustments
 *                      (the ADJUSTMENT total counts both directions as positive)
 */
public record DailySummary(
        LocalDate date,
        ZoneId timeZone,
        long totalMovements,
        long netAdjustment,
        List<MovementTotal> byType
) {
}
