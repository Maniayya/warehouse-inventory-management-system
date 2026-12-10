package com.maniayya.wms.report;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.report.dto.DailySummary;
import com.maniayya.wms.report.dto.LowStockItem;
import com.maniayya.wms.report.dto.StockValuation;
import com.maniayya.wms.report.dto.TopMovingProduct;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Reports (MANAGER)")
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** Always sorted by shortage, biggest first. */
    @GetMapping("/low-stock")
    public PageResponse<LowStockItem> lowStock(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return reportService.lowStockPage(warehouseId, category, PageRequest.of(page, size));
    }

    @GetMapping("/stock-valuation")
    public StockValuation valuation(@RequestParam(required = false) Long warehouseId) {
        return reportService.valuation(warehouseId);
    }

    @GetMapping("/top-moving")
    public List<TopMovingProduct> topMoving(
            @RequestParam(defaultValue = "30") @Min(1) @Max(365) int days,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit,
            @RequestParam(required = false) Long warehouseId) {
        return reportService.topMoving(days, limit, warehouseId);
    }

    @GetMapping("/daily-summary")
    public DailySummary dailySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long warehouseId) {
        return reportService.dailySummary(date, warehouseId);
    }
}
