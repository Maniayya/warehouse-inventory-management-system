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
import com.maniayya.wms.report.dto.MovementTotal;
import com.maniayya.wms.report.dto.StockValuation;
import com.maniayya.wms.report.dto.TopMovingProduct;
import com.maniayya.wms.report.dto.ValuationLine;
import com.maniayya.wms.warehouse.entity.Location;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only reports. The rows are loaded with one query each and summarised with Java Streams.
 * That is fine for thousands of rows; at millions, move the grouping into SQL.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private static final String NO_CATEGORY = "Uncategorized";

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final ReportProperties properties;
    private final Clock clock;

    // ------------------------------------------------------------ low stock

    /**
     * Active products whose free stock (on hand minus reserved) is BELOW their reorder level,
     * worst first. A product with no stock at all is included, which is why we start from the
     * products and not from the inventory rows.
     */
    public List<LowStockItem> lowStock(Long warehouseId, String category) {
        Map<Long, List<Inventory>> stockByProduct = inventoryRepository.findStock(warehouseId).stream()
                .collect(Collectors.groupingBy(row -> row.getProduct().getId()));

        return productRepository.findByActiveTrueAndReorderLevelGreaterThan(0).stream()
                .filter(product -> category == null || category.equalsIgnoreCase(product.getCategory()))
                .map(product -> toLowStockItem(product, stockByProduct.getOrDefault(product.getId(), List.of())))
                .filter(item -> item.shortage() > 0)
                .sorted(Comparator.comparingInt(LowStockItem::shortage).reversed()
                        .thenComparing(LowStockItem::sku))
                .toList();
    }

    /** The list is built in memory, so the page is cut out of it here. */
    public PageResponse<LowStockItem> lowStockPage(Long warehouseId, String category, Pageable pageable) {
        List<LowStockItem> all = lowStock(warehouseId, category);
        List<LowStockItem> content = all.stream()
                .skip(pageable.getOffset())
                .limit(pageable.getPageSize())
                .toList();
        int totalPages = (int) Math.ceil((double) all.size() / pageable.getPageSize());
        return new PageResponse<>(content, pageable.getPageNumber(), pageable.getPageSize(), all.size(), totalPages);
    }

    private LowStockItem toLowStockItem(Product product, List<Inventory> rows) {
        int onHand = rows.stream().mapToInt(Inventory::getQuantityOnHand).sum();
        int reserved = rows.stream().mapToInt(Inventory::getQuantityReserved).sum();
        int available = onHand - reserved;
        return new LowStockItem(product.getId(), product.getSku(), product.getName(), product.getCategory(),
                product.getReorderLevel(), onHand, reserved, available,
                Math.max(0, product.getReorderLevel() - available));
    }

    // ------------------------------------------------------------ valuation

    public StockValuation valuation(Long warehouseId) {
        List<Inventory> rows = inventoryRepository.findStock(warehouseId);
        return new StockValuation(
                units(rows),
                value(rows),
                groupValue(rows, row -> row.getLocation().getWarehouse().getCode()),
                groupValue(rows, row -> row.getProduct().getCategory() == null
                        ? NO_CATEGORY : row.getProduct().getCategory()));
    }

    private List<ValuationLine> groupValue(List<Inventory> rows, Function<Inventory, String> key) {
        return rows.stream()
                .collect(Collectors.groupingBy(key))
                .entrySet().stream()
                .map(group -> new ValuationLine(group.getKey(), units(group.getValue()), value(group.getValue())))
                .sorted(Comparator.comparing(ValuationLine::value).reversed().thenComparing(ValuationLine::name))
                .toList();
    }

    private long units(List<Inventory> rows) {
        return rows.stream().mapToLong(Inventory::getQuantityOnHand).sum();
    }

    private BigDecimal value(List<Inventory> rows) {
        return rows.stream()
                .map(row -> row.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(row.getQuantityOnHand())))
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
    }

    // ------------------------------------------------------------ top moving

    /** Most picked products in the last "days" days: what is actually going out to customers. */
    public List<TopMovingProduct> topMoving(int days, int limit, Long warehouseId) {
        Instant now = clock.instant();
        Map<Long, List<StockMovement>> picks = movements(now.minus(Duration.ofDays(days)), now.plusSeconds(1), warehouseId)
                .stream()
                .filter(movement -> movement.getType() == MovementType.PICK)
                .collect(Collectors.groupingBy(movement -> movement.getProduct().getId()));

        return picks.values().stream()
                .map(this::toTopMoving)
                .sorted(Comparator.comparingLong(TopMovingProduct::unitsPicked).reversed()
                        .thenComparing(TopMovingProduct::sku))
                .limit(limit)
                .toList();
    }

    private TopMovingProduct toTopMoving(List<StockMovement> picks) {
        Product product = picks.getFirst().getProduct();
        long units = picks.stream().mapToLong(StockMovement::getQuantity).sum();
        return new TopMovingProduct(product.getId(), product.getSku(), product.getName(), units, picks.size());
    }

    // ------------------------------------------------------------ daily summary

    /** Totals per movement type for one calendar day. A null date means today. */
    public DailySummary dailySummary(LocalDate date, Long warehouseId) {
        LocalDate day = date != null ? date : LocalDate.now(clock.withZone(properties.timeZone()));
        Instant from = day.atStartOfDay(properties.timeZone()).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(properties.timeZone()).toInstant();
        List<StockMovement> movements = movements(from, to, warehouseId);

        Map<MovementType, List<StockMovement>> byType = movements.stream()
                .collect(Collectors.groupingBy(StockMovement::getType));

        // every type appears, with zeros, so the shape of the answer never changes
        List<MovementTotal> totals = Arrays.stream(MovementType.values())
                .map(type -> {
                    List<StockMovement> ofType = byType.getOrDefault(type, List.of());
                    return new MovementTotal(type, ofType.size(),
                            ofType.stream().mapToLong(StockMovement::getQuantity).sum());
                })
                .toList();

        long netAdjustment = byType.getOrDefault(MovementType.ADJUSTMENT, List.of()).stream()
                .mapToLong(movement -> movement.getToLocation() != null ? movement.getQuantity() : -movement.getQuantity())
                .sum();

        return new DailySummary(day, properties.timeZone(), movements.size(), netAdjustment, totals);
    }

    // ------------------------------------------------------------ helpers

    private List<StockMovement> movements(Instant from, Instant to, Long warehouseId) {
        return movementRepository.findBetween(from, to).stream()
                .filter(movement -> warehouseId == null
                        || inWarehouse(movement.getFromLocation(), warehouseId)
                        || inWarehouse(movement.getToLocation(), warehouseId))
                .toList();
    }

    private boolean inWarehouse(Location location, Long warehouseId) {
        return location != null && location.getWarehouse().getId().equals(warehouseId);
    }
}
