package com.maniayya.wms.outbound.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.inventory.entity.Inventory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** "Order line X reserved this many units from this inventory row." */
@Getter
@Setter
@Entity
@Table(name = "outbound_allocations")
public class OutboundAllocation extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "outbound_order_line_id", nullable = false)
    private OutboundOrderLine line;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventory_id", nullable = false)
    private Inventory inventory;

    @Column(nullable = false)
    private int quantity;
}
