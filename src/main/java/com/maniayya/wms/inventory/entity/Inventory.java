package com.maniayya.wms.inventory.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * How much of one product sits in one location.
 * There are no setters: quantities change only through the methods below,
 * so the "never negative" rule cannot be skipped.
 */
@Getter
@Entity
@Table(name = "inventory")
@NoArgsConstructor(access = AccessLevel.PROTECTED)   // required by JPA
public class Inventory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @Column(nullable = false)
    private int quantityOnHand;

    @Column(nullable = false)
    private int quantityReserved;

    /** Optimistic locking: Hibernate increases this on every update and checks it. */
    @Version
    @Column(nullable = false)
    private long version;

    public Inventory(Product product, Location location) {
        this.product = product;
        this.location = location;
    }

    /** Stock that is free to move or to promise to an order. */
    public int getQuantityAvailable() {
        return quantityOnHand - quantityReserved;
    }

    public void add(int quantity) {
        requirePositive(quantity);
        quantityOnHand += quantity;
    }

    /** Removes free stock. Reserved stock cannot be taken. */
    public void remove(int quantity) {
        requirePositive(quantity);
        if (quantity > getQuantityAvailable()) {
            throw new BusinessRuleException("Not enough stock of " + product.getSku() + " in "
                    + location.getCode() + ": requested " + quantity + ", available " + getQuantityAvailable());
        }
        quantityOnHand -= quantity;
    }

    /** Promises free stock to an order. On-hand does not change yet. */
    public void reserve(int quantity) {
        requirePositive(quantity);
        if (quantity > getQuantityAvailable()) {
            throw new BusinessRuleException("Cannot reserve " + quantity + " of " + product.getSku() + " in "
                    + location.getCode() + ": only " + getQuantityAvailable() + " available");
        }
        quantityReserved += quantity;
    }

    /** Gives a promise back (order cancelled). */
    public void release(int quantity) {
        requirePositive(quantity);
        requireReserved(quantity);
        quantityReserved -= quantity;
    }

    /** Takes reserved stock out of the location: reserved and on-hand both go down. */
    public void pick(int quantity) {
        requirePositive(quantity);
        requireReserved(quantity);
        quantityReserved -= quantity;
        quantityOnHand -= quantity;
    }

    private void requireReserved(int quantity) {
        if (quantity > quantityReserved) {
            throw new BusinessRuleException("Only " + quantityReserved + " of " + product.getSku()
                    + " is reserved in " + location.getCode() + ", cannot use " + quantity);
        }
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleException("Quantity must be greater than 0");
        }
    }
}
