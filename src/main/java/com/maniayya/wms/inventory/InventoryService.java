package com.maniayya.wms.inventory;

import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.dto.InventoryResponse;
import com.maniayya.wms.inventory.dto.StockMovementResponse;
import com.maniayya.wms.inventory.dto.TransferRequest;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.entity.Location;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryService {

    /** Replaced by the logged-in username in Phase 7. */
    private static final String CURRENT_USER = "system";

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final LocationRepository locationRepository;
    private final InventoryMapper inventoryMapper;

    public PageResponse<InventoryResponse> search(
            Long productId, Long warehouseId, Long locationId, Pageable pageable) {
        Specification<Inventory> filter = Specification.allOf(List.of(
                Filters.equalTo("product.id", productId),
                Filters.equalTo("location.warehouse.id", warehouseId),
                Filters.equalTo("location.id", locationId)));
        return PageResponse.from(inventoryRepository.findAll(filter, pageable).map(inventoryMapper::toResponse));
    }

    /**
     * Moves free stock from one location to another. Both quantities and the audit record
     * are saved together or not at all.
     *
     * If another request changed the same row first, the whole transaction is run once more
     * with fresh data. @Retryable wraps around @Transactional, so each attempt is a new transaction.
     * DataIntegrityViolationException covers two requests creating the same new inventory row.
     */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public StockMovementResponse transfer(TransferRequest request) {
        if (request.fromLocationId().equals(request.toLocationId())) {
            throw new BusinessRuleException("Source and destination must be different locations");
        }
        Product product = findProduct(request.productId());
        Location from = findLocation(request.fromLocationId());
        Location to = findLocation(request.toLocationId());
        requireActive(to);

        Inventory source = inventoryRepository.findByProductIdAndLocationId(product.getId(), from.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "No stock of " + product.getSku() + " in " + from.getCode()));
        source.remove(request.quantity());

        Inventory destination = inventoryRepository.findByProductIdAndLocationId(product.getId(), to.getId())
                .orElseGet(() -> inventoryRepository.save(new Inventory(product, to)));
        destination.add(request.quantity());

        StockMovement movement = movementRepository.save(StockMovement.builder()
                .product(product)
                .fromLocation(from)
                .toLocation(to)
                .quantity(request.quantity())
                .type(MovementType.TRANSFER)
                .referenceNo(request.referenceNo())
                .performedBy(CURRENT_USER)
                .build());

        log.info("Transferring {} x {} from {} to {}",
                request.quantity(), product.getSku(), from.getCode(), to.getCode());
        return inventoryMapper.toResponse(movement);
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Product not found: " + id));
    }

    private Location findLocation(Long id) {
        return locationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Location not found: " + id));
    }

    private void requireActive(Location location) {
        if (!location.isActive() || !location.getWarehouse().isActive()) {
            throw new BusinessRuleException("Cannot move stock into inactive location " + location.getCode());
        }
    }
}
