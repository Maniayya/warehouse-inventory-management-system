package com.maniayya.wms.inbound.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.product.entity.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "inbound_order_lines")
public class InboundOrderLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inbound_order_id", nullable = false)
    private InboundOrder inboundOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private int expectedQty;

    @Column(nullable = false)
    private int receivedQty;

    @Column(nullable = false)
    private int putawayQty;

    /** Received but not yet moved to storage. */
    public int getPutawayRemaining() {
        return receivedQty - putawayQty;
    }
}
