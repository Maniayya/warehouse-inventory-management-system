package com.maniayya.wms.outbound.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.warehouse.entity.Warehouse;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "outbound_orders")
public class OutboundOrder extends BaseEntity {

    @Column(nullable = false, unique = true, length = 30)
    private String orderNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(nullable = false, length = 120)
    private String customerName;

    private String shipToAddress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboundStatus status = OutboundStatus.CREATED;

    private Instant shippedAt;

    @Column(length = 50)
    private String createdBy;

    @Version
    private long version;

    @OneToMany(mappedBy = "outboundOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OutboundOrderLine> lines = new ArrayList<>();

    public void addLine(OutboundOrderLine line) {
        line.setOutboundOrder(this);
        lines.add(line);
    }
}
