package com.maniayya.wms.warehouse.entity;

import com.maniayya.wms.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A bin inside a warehouse, for example A-01-03. */
@Getter
@Setter
@Entity
@Table(name = "locations")
public class Location extends BaseEntity {

    // LAZY: load the warehouse only if it is actually used
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(nullable = false, length = 30)
    private String code;

    @Enumerated(EnumType.STRING)   // store "STORAGE", not a number
    @Column(nullable = false, length = 20)
    private LocationType type;

    private Integer capacity;      // null means no limit is defined

    @Column(nullable = false)
    private boolean active = true;
}
