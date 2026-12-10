package com.maniayya.wms.outbound;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.OrderNumbers;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.Reservation;
import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.outbound.dto.OutboundLineRequest;
import com.maniayya.wms.outbound.dto.OutboundOrderRequest;
import com.maniayya.wms.outbound.dto.OutboundOrderResponse;
import com.maniayya.wms.outbound.dto.OutboundOrderSummary;
import com.maniayya.wms.outbound.entity.OutboundAllocation;
import com.maniayya.wms.outbound.entity.OutboundOrder;
import com.maniayya.wms.outbound.entity.OutboundOrderLine;
import com.maniayya.wms.outbound.entity.OutboundStatus;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.WarehouseRepository;
import com.maniayya.wms.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CREATED -> ALLOCATED -> PICKED -> SHIPPED, or CANCELLED from CREATED / ALLOCATED.
 * Every action locks the order (see OutboundOrderRepository) and is retried once on a clash.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OutboundOrderService {

    private final OutboundOrderRepository orderRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;
    private final OutboundOrderMapper mapper;

    public PageResponse<OutboundOrderSummary> search(
            OutboundStatus status, Long warehouseId, String orderNo, String customer, Pageable pageable) {
        Specification<OutboundOrder> filter = Specification.allOf(List.of(
                Filters.equalTo("status", status),
                Filters.equalTo("warehouse.id", warehouseId),
                Filters.contains("orderNo", orderNo),
                Filters.contains("customerName", customer)));
        return PageResponse.from(orderRepository.findAll(filter, pageable).map(mapper::toSummary));
    }

    public OutboundOrderResponse get(Long id) {
        return mapper.toResponse(orderRepository.findById(id).orElseThrow(() -> orderNotFound(id)));
    }

    // ------------------------------------------------------------ create

    @Transactional
    public OutboundOrderResponse create(OutboundOrderRequest request) {
        Warehouse warehouse = warehouseRepository.findById(request.warehouseId())
                .orElseThrow(() -> new NotFoundException("Warehouse not found: " + request.warehouseId()));
        if (!warehouse.isActive()) {
            throw new BusinessRuleException("Warehouse " + warehouse.getCode() + " is inactive");
        }

        OutboundOrder order = new OutboundOrder();
        order.setOrderNo(OrderNumbers.generate("SO"));
        order.setWarehouse(warehouse);
        order.setCustomerName(request.customerName());
        order.setShipToAddress(request.shipToAddress());
        order.setCreatedBy(CurrentUser.name());

        Set<Long> seenProducts = new HashSet<>();
        for (OutboundLineRequest lineRequest : request.lines()) {
            if (!seenProducts.add(lineRequest.productId())) {
                throw new BusinessRuleException("Product " + lineRequest.productId() + " appears on more than one line");
            }
            OutboundOrderLine line = new OutboundOrderLine();
            line.setProduct(activeProduct(lineRequest.productId()));
            line.setOrderedQty(lineRequest.orderedQty());
            order.addLine(line);
        }

        orderRepository.save(order);
        log.info("Created outbound order {} with {} lines", order.getOrderNo(), order.getLines().size());
        return mapper.toResponse(order);
    }

    // ------------------------------------------------------------ allocate

    /**
     * CREATED -> ALLOCATED. Reserves the full ordered quantity of every line, oldest stock first.
     * If one line cannot be covered the exception rolls back the whole transaction,
     * so nothing stays reserved.
     */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public OutboundOrderResponse allocate(Long id) {
        OutboundOrder order = lockedOrder(id);
        requireStatus(order, "allocate", OutboundStatus.CREATED);

        for (OutboundOrderLine line : order.getLines()) {
            List<Reservation> reservations = stockService.reserveFifo(
                    line.getProduct(), order.getWarehouse().getId(), line.getOrderedQty());
            for (Reservation reservation : reservations) {
                OutboundAllocation allocation = new OutboundAllocation();
                allocation.setInventory(reservation.inventory());
                allocation.setQuantity(reservation.quantity());
                line.addAllocation(allocation);
            }
            line.setAllocatedQty(line.getOrderedQty());
        }
        order.setStatus(OutboundStatus.ALLOCATED);
        return saved(order, "allocated");
    }

    // ------------------------------------------------------------ pick

    /** ALLOCATED -> PICKED. Takes every reserved unit out of its location and logs a PICK movement. */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public OutboundOrderResponse pick(Long id) {
        OutboundOrder order = lockedOrder(id);
        requireStatus(order, "pick", OutboundStatus.ALLOCATED);

        for (OutboundOrderLine line : order.getLines()) {
            for (OutboundAllocation allocation : line.getAllocations()) {
                stockService.pick(allocation.getInventory(), allocation.getQuantity(), order.getOrderNo());
            }
            line.setPickedQty(line.getAllocatedQty());
        }
        order.setStatus(OutboundStatus.PICKED);
        return saved(order, "picked");
    }

    // ------------------------------------------------------------ ship

    /** PICKED -> SHIPPED. The stock already left at pick time, so this closes the order. */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public OutboundOrderResponse ship(Long id) {
        OutboundOrder order = lockedOrder(id);
        requireStatus(order, "ship", OutboundStatus.PICKED);

        order.setShippedAt(Instant.now());
        order.setStatus(OutboundStatus.SHIPPED);
        return saved(order, "shipped");
    }

    // ------------------------------------------------------------ cancel

    /** CREATED or ALLOCATED -> CANCELLED. Releases every reservation. */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public OutboundOrderResponse cancel(Long id) {
        OutboundOrder order = lockedOrder(id);
        requireStatus(order, "cancel", OutboundStatus.CREATED, OutboundStatus.ALLOCATED);

        for (OutboundOrderLine line : order.getLines()) {
            for (OutboundAllocation allocation : line.getAllocations()) {
                stockService.release(allocation.getInventory(), allocation.getQuantity());
            }
            line.getAllocations().clear();   // orphanRemoval deletes the rows
            line.setAllocatedQty(0);
        }
        order.setStatus(OutboundStatus.CANCELLED);
        return saved(order, "cancelled");
    }

    // ------------------------------------------------------------ helpers

    private OutboundOrderResponse saved(OutboundOrder order, String action) {
        orderRepository.flush();   // write now so the response shows the new updatedAt
        log.info("Outbound order {} {}", order.getOrderNo(), action);
        return mapper.toResponse(order);
    }

    private OutboundOrder lockedOrder(Long id) {
        return orderRepository.findWithLockById(id).orElseThrow(() -> orderNotFound(id));
    }

    private NotFoundException orderNotFound(Long id) {
        return new NotFoundException("Outbound order not found: " + id);
    }

    /** Rule 8: invalid status transitions are rejected. */
    private void requireStatus(OutboundOrder order, String action, OutboundStatus... allowed) {
        if (!List.of(allowed).contains(order.getStatus())) {
            throw new BusinessRuleException("Cannot " + action + " outbound order " + order.getOrderNo()
                    + ": status is " + order.getStatus() + ", expected " + List.of(allowed));
        }
    }

    private Product activeProduct(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Product not found: " + productId));
        if (!product.isActive()) {
            throw new BusinessRuleException("Product " + product.getSku() + " is inactive");
        }
        return product;
    }
}
