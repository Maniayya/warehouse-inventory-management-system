package com.maniayya.wms.alert;

import com.maniayya.wms.alert.dto.AlertCheckResult;
import com.maniayya.wms.alert.dto.AlertResponse;
import com.maniayya.wms.alert.entity.AlertStatus;
import com.maniayya.wms.alert.entity.LowStockAlert;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.report.ReportService;
import com.maniayya.wms.report.dto.LowStockItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LowStockAlertService {

    private final LowStockAlertRepository alertRepository;
    private final ProductRepository productRepository;
    private final ReportService reportService;
    private final Clock clock;

    public PageResponse<AlertResponse> search(AlertStatus status, Pageable pageable) {
        return PageResponse.from(alertRepository.findAll(Filters.equalTo("status", status), pageable)
                .map(this::toResponse));
    }

    /**
     * Brings the alerts in line with the stock: opens one for each newly low product,
     * refreshes the ones still low, and resolves the rest. Running it twice changes nothing.
     */
    @Transactional
    public AlertCheckResult check() {
        Map<Long, LowStockAlert> open = alertRepository.findByStatus(AlertStatus.OPEN).stream()
                .collect(Collectors.toMap(alert -> alert.getProduct().getId(), Function.identity()));
        int opened = 0;
        int stillOpen = 0;

        for (LowStockItem item : reportService.lowStock(null, null)) {
            LowStockAlert alert = open.remove(item.productId());
            if (alert == null) {
                alert = new LowStockAlert();
                alert.setProduct(productRepository.getReferenceById(item.productId()));
                opened++;
                log.warn("Low stock: {} has {} available, reorder level is {}",
                        item.sku(), item.available(), item.reorderLevel());
            } else {
                stillOpen++;
            }
            alert.setAvailableQty(item.available());
            alert.setReorderLevel(item.reorderLevel());
            alertRepository.save(alert);
        }

        // whatever is left was open but is no longer low
        open.values().forEach(alert -> {
            alert.setStatus(AlertStatus.RESOLVED);
            alert.setResolvedAt(clock.instant());
        });

        log.info("Low-stock check: {} new, {} still open, {} resolved", opened, stillOpen, open.size());
        return new AlertCheckResult(opened, stillOpen, open.size());
    }

    private AlertResponse toResponse(LowStockAlert alert) {
        return new AlertResponse(alert.getId(), alert.getProduct().getId(), alert.getProduct().getSku(),
                alert.getAvailableQty(), alert.getReorderLevel(), alert.getStatus(),
                alert.getCreatedAt(), alert.getUpdatedAt(), alert.getResolvedAt());
    }
}
