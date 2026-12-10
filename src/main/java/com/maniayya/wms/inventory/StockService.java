package com.maniayya.wms.inventory;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.LocationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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

    /** Where an order may take stock from. */
    private static final Set<LocationType> ALLOCATABLE_TYPES = EnumSet.of(LocationType.STORAGE, LocationType.PICKING);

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

    /**
     * Reserves stock for an order, taking from the oldest inventory rows first (FIFO).
     * Only STORAGE and PICKING locations of the warehouse count: goods still in RECEIVING
     * are not ready to sell. Fails, reserving nothing, if there is not enough.
     */
    public List<Reservation> reserveFifo(Product product, Long warehouseId, int quantity) {
        List<Inventory> candidates =
                inventoryRepository.findAllocatable(product.getId(), warehouseId, ALLOCATABLE_TYPES);
        int available = candidates.stream().mapToInt(Inventory::getQuantityAvailable).sum();
        if (available < quantity) {
            throw new BusinessRuleException("Not enough stock of " + product.getSku()
                    + ": requested " + quantity + ", available " + available);
        }

        List<Reservation> reservations = new ArrayList<>();
        int remaining = quantity;
        for (Inventory inventory : candidates) {
            if (remaining == 0) {
                break;
            }
            int taken = Math.min(remaining, inventory.getQuantityAvailable());
            inventory.reserve(taken);
            reservations.add(new Reservation(inventory, taken));
            remaining -= taken;
        }
        log.info("Reserved {} x {} from {} location(s)", quantity, product.getSku(), reservations.size());
        return reservations;
    }

    /** Gives reserved stock back (order cancelled). No movement: on-hand did not change. */
    public void release(Inventory inventory, int quantity) {
        inventory.release(quantity);
        log.info("Released {} x {} in {}", quantity, inventory.getProduct().getSku(),
                inventory.getLocation().getCode());
    }

    /** Takes reserved stock out of its location for an order (reserved and on-hand go down). */
    public StockMovement pick(Inventory inventory, int quantity, String referenceNo) {
        inventory.pick(quantity);
        log.info("Picked {} x {} from {} (ref {})", quantity, inventory.getProduct().getSku(),
                inventory.getLocation().getCode(), referenceNo);
        return record(inventory.getProduct(), inventory.getLocation(), null, quantity,
                MovementType.PICK, referenceNo);
    }

    /**
     * A correction found by counting: positive adds stock, negative removes it.
     * Removing can only take free stock, so the quantity can never go below zero or below
     * what is reserved. The movement has a destination when stock appears, a source when it goes.
     */
    public StockMovement adjust(Product product, Location location, int quantityChange, String referenceNo) {
        if (quantityChange > 0) {
            findOrCreate(product, location).add(quantityChange);
            log.info("Adjusted +{} x {} in {} (ref {})", quantityChange, product.getSku(), location.getCode(), referenceNo);
            return record(product, null, location, quantityChange, MovementType.ADJUSTMENT, referenceNo);
        }
        Inventory inventory = inventoryRepository.findByProductIdAndLocationId(product.getId(), location.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "No stock of " + product.getSku() + " in " + location.getCode()));
        inventory.remove(-quantityChange);
        log.info("Adjusted {} x {} in {} (ref {})", quantityChange, product.getSku(), location.getCode(), referenceNo);
        return record(product, location, null, -quantityChange, MovementType.ADJUSTMENT, referenceNo);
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
