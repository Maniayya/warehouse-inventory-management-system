package com.maniayya.wms.inbound.entity;

import com.maniayya.wms.common.BaseEntity;
import com.maniayya.wms.warehouse.entity.Location;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "inbound_orders")
public class InboundOrder extends BaseEntity {

    @Column(nullable = false, unique = true, length = 30)
    private String orderNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(nullable = false, length = 120)
    private String supplierName;

    @Column(length = 50)
    private String referenceNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InboundStatus status = InboundStatus.CREATED;

    private LocalDate expectedDate;

    /** Set when the goods are received; putaway moves stock out of here. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiving_location_id")
    private Location receivingLocation;

    @Column(length = 50)
    private String createdBy;

    @Version
    private long version;

    // cascade: saving the order saves its lines
    @OneToMany(mappedBy = "inboundOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<InboundOrderLine> lines = new ArrayList<>();

    public void addLine(InboundOrderLine line) {
        line.setInboundOrder(this);
        lines.add(line);
    }
}
