package com.maniayya.wms.report;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.inventory.StockMovementRepository;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.report.dto.DailySummary;
import com.maniayya.wms.report.dto.LowStockItem;
import com.maniayya.wms.report.dto.StockValuation;
import com.maniayya.wms.report.dto.TopMovingProduct;
import com.maniayya.wms.report.dto.ValuationLine;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    /** 20:00 UTC on the 9th is already 01:30 on the 10th in India. */
    private static final Instant NOW = Instant.parse("2026-12-09T20:00:00Z");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Mock InventoryRepository inventoryRepository;
    @Mock StockMovementRepository movementRepository;
    @Mock ProductRepository productRepository;

    private ReportService service;
    private Location chennai;
    private Location mumbai;

    @BeforeEach
    void setUp() {
        service = new ReportService(inventoryRepository, movementRepository, productRepository,
                new ReportProperties(INDIA), Clock.fixed(NOW, ZoneOffset.UTC));
        chennai = location(1L, "CHN");
        mumbai = location(2L, "MUM");
    }

    // ------------------------------------------------------------ low stock

    @Test
    void lowStockUsesFreeStockAcrossLocationsAndSortsByShortage() {
        Product bolt = product(1L, "BOLT", "Fasteners", 100, "1");
        Product nut = product(2L, "NUT", "Fasteners", 10, "1");
        Product glove = product(3L, "GLOVE", "Safety", 5, "1");
        Product none = product(4L, "NONE", null, 3, "1");
        Inventory boltA = stock(bolt, chennai, 60);
        boltA.reserve(30);                                  // 30 free
        Inventory boltB = stock(bolt, mumbai, 20);          // 20 free
        when(productRepository.findByActiveTrueAndReorderLevelGreaterThan(0)).thenReturn(List.of(bolt, nut, glove, none));
        when(inventoryRepository.findStock(null))
                .thenReturn(List.of(boltA, boltB, stock(nut, chennai, 10), stock(glove, chennai, 1)));

        List<LowStockItem> low = service.lowStock(null, null);

        // NUT has exactly its reorder level, so it is not low; NONE has no stock at all
        assertThat(low).extracting(LowStockItem::sku).containsExactly("BOLT", "GLOVE", "NONE");
        LowStockItem first = low.getFirst();
        assertThat(first.onHand()).isEqualTo(80);
        assertThat(first.reserved()).isEqualTo(30);
        assertThat(first.available()).isEqualTo(50);
        assertThat(first.shortage()).isEqualTo(50);
    }

    @Test
    void lowStockCanFilterByCategoryAndPages() {
        Product bolt = product(1L, "BOLT", "Fasteners", 100, "1");
        Product nut = product(2L, "NUT", "Fasteners", 50, "1");
        Product glove = product(3L, "GLOVE", "Safety", 5, "1");
        when(productRepository.findByActiveTrueAndReorderLevelGreaterThan(0)).thenReturn(List.of(bolt, nut, glove));
        when(inventoryRepository.findStock(null)).thenReturn(List.of());

        PageResponse<LowStockItem> page = service.lowStockPage(null, "fasteners", PageRequest.of(1, 1));

        assertThat(page.content()).extracting(LowStockItem::sku).containsExactly("NUT");
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    // ------------------------------------------------------------ valuation

    @Test
    void valuationAddsUpByWarehouseAndCategory() {
        Product bolt = product(1L, "BOLT", "Fasteners", 0, "0.15");
        Product glove = product(2L, "GLOVE", null, 0, "3.40");
        when(inventoryRepository.findStock(null)).thenReturn(List.of(
                stock(bolt, chennai, 1000), stock(bolt, mumbai, 100), stock(glove, chennai, 10)));

        StockValuation valuation = service.valuation(null);

        assertThat(valuation.totalUnits()).isEqualTo(1110);
        assertThat(valuation.totalValue()).isEqualByComparingTo("199.00");
        assertThat(valuation.byWarehouse()).extracting(ValuationLine::name).containsExactly("CHN", "MUM");
        assertThat(valuation.byWarehouse().getFirst().value()).isEqualByComparingTo("184.00");
        assertThat(valuation.byCategory()).extracting(ValuationLine::name)
                .containsExactly("Fasteners", "Uncategorized");
    }

    @Test
    void emptyWarehouseIsWorthZero() {
        when(inventoryRepository.findStock(9L)).thenReturn(List.of());

        StockValuation valuation = service.valuation(9L);

        assertThat(valuation.totalValue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(valuation.byWarehouse()).isEmpty();
    }

    // ------------------------------------------------------------ top moving

    @Test
    void topMovingCountsOnlyPicksAndKeepsTheBiggest() {
        Product bolt = product(1L, "BOLT", null, 0, "1");
        Product nut = product(2L, "NUT", null, 0, "1");
        Product glove = product(3L, "GLOVE", null, 0, "1");
        when(movementRepository.findBetween(any(), any())).thenReturn(List.of(
                movement(bolt, MovementType.PICK, 5, chennai, null),
                movement(bolt, MovementType.PICK, 7, chennai, null),
                movement(nut, MovementType.PICK, 20, chennai, null),
                movement(glove, MovementType.PICK, 1, chennai, null),
                movement(glove, MovementType.RECEIPT, 999, null, chennai)));

        List<TopMovingProduct> top = service.topMoving(7, 2, null);

        assertThat(top).extracting(TopMovingProduct::sku).containsExactly("NUT", "BOLT");
        assertThat(top.get(1).unitsPicked()).isEqualTo(12);
        assertThat(top.get(1).pickCount()).isEqualTo(2);
        verify(movementRepository).findBetween(Instant.parse("2026-12-02T20:00:00Z"), NOW.plusSeconds(1));
    }

    // ------------------------------------------------------------ daily summary

    @Test
    void todayIsDecidedByTheConfiguredTimeZone() {
        when(movementRepository.findBetween(any(), any())).thenReturn(List.of());

        DailySummary summary = service.dailySummary(null, null);

        assertThat(summary.date()).isEqualTo(LocalDate.of(2026, 12, 10));   // not the 9th, as in UTC
        verify(movementRepository).findBetween(
                Instant.parse("2026-12-09T18:30:00Z"), Instant.parse("2026-12-10T18:30:00Z"));
    }

    @Test
    void summaryTotalsPerTypeNetAdjustmentAndWarehouseFilter() {
        Product bolt = product(1L, "BOLT", null, 0, "1");
        when(movementRepository.findBetween(any(), any())).thenReturn(List.of(
                movement(bolt, MovementType.RECEIPT, 100, null, chennai),
                movement(bolt, MovementType.ADJUSTMENT, 8, null, chennai),
                movement(bolt, MovementType.ADJUSTMENT, 3, chennai, null),
                movement(bolt, MovementType.RECEIPT, 500, null, mumbai)));

        DailySummary summary = service.dailySummary(LocalDate.of(2026, 12, 10), 1L);

        assertThat(summary.totalMovements()).isEqualTo(3);
        assertThat(summary.netAdjustment()).isEqualTo(5);
        assertThat(summary.byType()).hasSize(MovementType.values().length);
        assertThat(summary.byType()).filteredOn(total -> total.type() == MovementType.RECEIPT)
                .singleElement().satisfies(total -> assertThat(total.units()).isEqualTo(100));
        assertThat(summary.byType()).filteredOn(total -> total.type() == MovementType.ADJUSTMENT)
                .singleElement().satisfies(total -> assertThat(total.units()).isEqualTo(11));
    }

    // ------------------------------------------------------------ helpers

    private Product product(long id, String sku, String category, int reorderLevel, String price) {
        Product product = new Product();
        product.setSku(sku);
        product.setName(sku);
        product.setCategory(category);
        product.setReorderLevel(reorderLevel);
        product.setUnitPrice(new BigDecimal(price));
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private Location location(long warehouseId, String warehouseCode) {
        Warehouse warehouse = new Warehouse();
        warehouse.setCode(warehouseCode);
        ReflectionTestUtils.setField(warehouse, "id", warehouseId);
        Location location = new Location();
        location.setWarehouse(warehouse);
        return location;
    }

    private Inventory stock(Product product, Location location, int quantity) {
        Inventory inventory = new Inventory(product, location);
        inventory.add(quantity);
        return inventory;
    }

    private StockMovement movement(Product product, MovementType type, int quantity, Location from, Location to) {
        return StockMovement.builder().product(product).type(type).quantity(quantity)
                .fromLocation(from).toLocation(to).build();
    }
}
