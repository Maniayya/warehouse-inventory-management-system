package com.maniayya.wms.outbound.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.product.entity.Product;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "outbound_order_lines")
public class OutboundOrderLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "outbound_order_id", nullable = false)
    private OutboundOrder outboundOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private int orderedQty;

    @Column(nullable = false)
    private int allocatedQty;

    @Column(nullable = false)
    private int pickedQty;

    /** Which inventory rows are reserved for this line. Emptied again if the order is cancelled. */
    @OneToMany(mappedBy = "line", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OutboundAllocation> allocations = new ArrayList<>();

    public void addAllocation(OutboundAllocation allocation) {
        allocation.setLine(this);
        allocations.add(allocation);
    }
}
