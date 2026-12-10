package com.maniayya.wms.alert;

import com.maniayya.wms.alert.dto.AlertCheckResult;
import com.maniayya.wms.alert.entity.AlertStatus;
import com.maniayya.wms.alert.entity.LowStockAlert;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.report.ReportService;
import com.maniayya.wms.report.dto.LowStockItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LowStockAlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T02:30:00Z");

    @Mock LowStockAlertRepository alertRepository;
    @Mock ProductRepository productRepository;
    @Mock ReportService reportService;

    private LowStockAlertService service;

    @BeforeEach
    void setUp() {
        service = new LowStockAlertService(alertRepository, productRepository, reportService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void opensAnAlertForANewlyLowProduct() {
        Product bolt = product(1L);
        when(alertRepository.findByStatus(AlertStatus.OPEN)).thenReturn(List.of());
        when(reportService.lowStock(null, null)).thenReturn(List.of(low(1L, 4)));
        when(productRepository.getReferenceById(1L)).thenReturn(bolt);

        AlertCheckResult result = service.check();

        assertThat(result).isEqualTo(new AlertCheckResult(1, 0, 0));
        ArgumentCaptor<LowStockAlert> saved = ArgumentCaptor.forClass(LowStockAlert.class);
        verify(alertRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(AlertStatus.OPEN);
        assertThat(saved.getValue().getAvailableQty()).isEqualTo(4);
        assertThat(saved.getValue().getReorderLevel()).isEqualTo(10);
    }

    @Test
    void updatesTheOpenAlertInsteadOfAddingASecond() {
        LowStockAlert existing = openAlert(1L, 4);
        when(alertRepository.findByStatus(AlertStatus.OPEN)).thenReturn(List.of(existing));
        when(reportService.lowStock(null, null)).thenReturn(List.of(low(1L, 2)));

        AlertCheckResult result = service.check();

        assertThat(result).isEqualTo(new AlertCheckResult(0, 1, 0));
        assertThat(existing.getAvailableQty()).isEqualTo(2);
        verify(productRepository, never()).getReferenceById(any());
    }

    @Test
    void resolvesAlertsWhenStockHasRecovered() {
        LowStockAlert existing = openAlert(1L, 4);
        when(alertRepository.findByStatus(AlertStatus.OPEN)).thenReturn(List.of(existing));
        when(reportService.lowStock(null, null)).thenReturn(List.of());

        AlertCheckResult result = service.check();

        assertThat(result).isEqualTo(new AlertCheckResult(0, 0, 1));
        assertThat(existing.getStatus()).isEqualTo(AlertStatus.RESOLVED);
        assertThat(existing.getResolvedAt()).isEqualTo(NOW);
    }

    private Product product(long id) {
        Product product = new Product();
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private LowStockAlert openAlert(long productId, int available) {
        LowStockAlert alert = new LowStockAlert();
        alert.setProduct(product(productId));
        alert.setAvailableQty(available);
        return alert;
    }

    private LowStockItem low(long productId, int available) {
        return new LowStockItem(productId, "SKU" + productId, "name", null, 10, available, 0, available, 10 - available);
    }
}
