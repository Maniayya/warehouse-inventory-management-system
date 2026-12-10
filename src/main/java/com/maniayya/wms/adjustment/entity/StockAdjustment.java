package com.maniayya.wms.adjustment.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** A request to correct stock: +5 (found extra) or -3 (damaged, lost). */
@Getter
@Setter
@Entity
@Table(name = "stock_adjustments")
public class StockAdjustment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    /** Positive adds stock, negative removes it. Never 0. */
    @Column(nullable = false)
    private int quantityChange;

    @Column(nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AdjustmentStatus status = AdjustmentStatus.PENDING;

    @Column(length = 50)
    private String requestedBy;

    @Column(length = 50)
    private String reviewedBy;

    private Instant reviewedAt;

    @Version
    private long version;
}
