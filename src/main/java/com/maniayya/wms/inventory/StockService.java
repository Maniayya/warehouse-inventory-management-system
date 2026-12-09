package com.maniayya.wms.inventory;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change to stock goes through this class, so the rules are written once:
 * stock never goes negative, and each change writes a StockMovement.
 *
 * MANDATORY means the caller must already have a transaction. The stock change,
 * the movement and the caller's own updates then commit together or not at all.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;

    /** Goods arrive from outside the warehouse. */
    public StockMovement receive(Product product, Location to, int quantity, String referenceNo) {
        findOrCreate(product, to).add(quantity);
        log.info("Received {} x {} into {} (ref {})", quantity, product.getSku(), to.getCode(), referenceNo);
        return record(product, null, to, quantity, MovementType.RECEIPT, referenceNo);
    }

    /** Stock moves from one location to another (transfer, putaway). */
    public StockMovement move(Product product, Location from, Location to, int quantity,
                              MovementType type, String referenceNo) {
        Inventory source = inventoryRepository.findByProductIdAndLocationId(product.getId(), from.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "No stock of " + product.getSku() + " in " + from.getCode()));
        source.remove(quantity);
        findOrCreate(product, to).add(quantity);
        log.info("Moved {} x {} from {} to {} ({}, ref {})",
                quantity, product.getSku(), from.getCode(), to.getCode(), type, referenceNo);
        return record(product, from, to, quantity, type, referenceNo);
    }

    private Inventory findOrCreate(Product product, Location location) {
        return inventoryRepository.findByProductIdAndLocationId(product.getId(), location.getId())
                .orElseGet(() -> inventoryRepository.save(new Inventory(product, location)));
    }

    private StockMovement record(Product product, Location from, Location to, int quantity,
                                 MovementType type, String referenceNo) {
        return movementRepository.save(StockMovement.builder()
                .product(product)
                .fromLocation(from)
                .toLocation(to)
                .quantity(quantity)
                .type(type)
                .referenceNo(referenceNo)
                .performedBy(CurrentUser.name())
                .build());
    }
}
