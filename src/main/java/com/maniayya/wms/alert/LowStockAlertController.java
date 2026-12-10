package com.maniayya.wms.alert;

import com.maniayya.wms.alert.dto.AlertCheckResult;
import com.maniayya.wms.alert.dto.AlertResponse;
import com.maniayya.wms.alert.entity.AlertStatus;
import com.maniayya.wms.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reports (MANAGER)")
@RestController
@RequestMapping("/api/v1/reports/low-stock")
@RequiredArgsConstructor
public class LowStockAlertController {

    private final LowStockAlertService alertService;

    @GetMapping("/alerts")
    public PageResponse<AlertResponse> alerts(
            @RequestParam(required = false) AlertStatus status,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return alertService.search(status, pageable);
    }

    @Operation(summary = "Run the scheduled low-stock check now")
    @PostMapping("/check")
    public AlertCheckResult check() {
        return alertService.check();
    }
}
