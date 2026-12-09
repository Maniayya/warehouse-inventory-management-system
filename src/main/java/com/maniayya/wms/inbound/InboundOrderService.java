package com.maniayya.wms.inbound;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.OrderNumbers;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inbound.dto.InboundLineRequest;
import com.maniayya.wms.inbound.dto.InboundOrderRequest;
import com.maniayya.wms.inbound.dto.InboundOrderResponse;
import com.maniayya.wms.inbound.dto.InboundOrderSummary;
import com.maniayya.wms.inbound.dto.PutawayEntryRequest;
import com.maniayya.wms.inbound.dto.PutawayRequest;
import com.maniayya.wms.inbound.dto.ReceiveLineRequest;
import com.maniayya.wms.inbound.dto.ReceiveRequest;
import com.maniayya.wms.inbound.entity.InboundOrder;
import com.maniayya.wms.inbound.entity.InboundOrderLine;
import com.maniayya.wms.inbound.entity.InboundStatus;
import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.WarehouseRepository;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.LocationType;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InboundOrderService {

    private final InboundOrderRepository orderRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final LocationRepository locationRepository;
    private final StockService stockService;
    private final InboundOrderMapper mapper;

    public PageResponse<InboundOrderSummary> search(
            InboundStatus status, Long warehouseId, String orderNo, String supplier, Pageable pageable) {
        Specification<InboundOrder> filter = Specification.allOf(List.of(
                Filters.equalTo("status", status),
                Filters.equalTo("warehouse.id", warehouseId),
                Filters.contains("orderNo", orderNo),
                Filters.contains("supplierName", supplier)));
        return PageResponse.from(orderRepository.findAll(filter, pageable).map(mapper::toSummary));
    }

    public InboundOrderResponse get(Long id) {
        return mapper.toResponse(orderRepository.findById(id)
                .orElseThrow(() -> orderNotFound(id)));
    }

    // ------------------------------------------------------------ create

    @Transactional
    public InboundOrderResponse create(InboundOrderRequest request) {
        Warehouse warehouse = warehouseRepository.findById(request.warehouseId())
                .orElseThrow(() -> new NotFoundException("Warehouse not found: " + request.warehouseId()));
        if (!warehouse.isActive()) {
            throw new BusinessRuleException("Warehouse " + warehouse.getCode() + " is inactive");
        }

        InboundOrder order = new InboundOrder();
        order.setOrderNo(OrderNumbers.generate("IB"));
        order.setWarehouse(warehouse);
        order.setSupplierName(request.supplierName());
        order.setReferenceNo(request.referenceNo());
        order.setExpectedDate(request.expectedDate());
        order.setCreatedBy(CurrentUser.name());

        Set<Long> seenProducts = new HashSet<>();
        for (InboundLineRequest lineRequest : request.lines()) {
            if (!seenProducts.add(lineRequest.productId())) {
                throw new BusinessRuleException("Product " + lineRequest.productId() + " appears on more than one line");
            }
            InboundOrderLine line = new InboundOrderLine();
            line.setProduct(activeProduct(lineRequest.productId()));
            line.setExpectedQty(lineRequest.expectedQty());
            order.addLine(line);
        }

        orderRepository.save(order);
        log.info("Created inbound order {} with {} lines", order.getOrderNo(), order.getLines().size());
        return mapper.toResponse(order);
    }

    // ------------------------------------------------------------ receive

    /**
     * CREATED -> RECEIVED. Adds the goods to a RECEIVING location of the order's warehouse.
     * A failed attempt because of a concurrent change is run once more (see InventoryService.transfer).
     */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public InboundOrderResponse receive(Long id, ReceiveRequest request) {
        InboundOrder order = lockedOrder(id);
        requireStatus(order, InboundStatus.CREATED, "receive");

        Location location = requireUsableLocation(order, request.locationId(), LocationType.RECEIVING);
        Map<Long, Integer> quantities = quantitiesToReceive(order, request);
        int total = quantities.values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            throw new BusinessRuleException("Nothing to receive: all quantities are 0");
        }

        for (InboundOrderLine line : order.getLines()) {
            int quantity = quantities.getOrDefault(line.getId(), 0);
            if (quantity > 0) {
                line.setReceivedQty(quantity);
                stockService.receive(line.getProduct(), location, quantity, order.getOrderNo());
            }
        }
        order.setReceivingLocation(location);
        order.setStatus(InboundStatus.RECEIVED);
        orderRepository.flush();   // write now so the response shows the new updatedAt
        log.info("Inbound order {} received into {}", order.getOrderNo(), location.getCode());
        return mapper.toResponse(order);
    }

    private Map<Long, Integer> quantitiesToReceive(InboundOrder order, ReceiveRequest request) {
        Map<Long, Integer> quantities = new HashMap<>();
        if (request.lines() == null || request.lines().isEmpty()) {
            order.getLines().forEach(line -> quantities.put(line.getId(), line.getExpectedQty()));
            return quantities;
        }
        for (ReceiveLineRequest entry : request.lines()) {
            InboundOrderLine line = findLine(order, entry.lineId());
            if (entry.quantity() > line.getExpectedQty()) {
                throw new BusinessRuleException("Line " + line.getId() + ": cannot receive " + entry.quantity()
                        + ", only " + line.getExpectedQty() + " expected");
            }
            if (quantities.put(line.getId(), entry.quantity()) != null) {
                throw new BusinessRuleException("Line " + line.getId() + " is listed more than once");
            }
        }
        return quantities;
    }

    // ------------------------------------------------------------ putaway

    /**
     * Moves received goods from the receiving location into STORAGE locations.
     * It can be called several times; the order becomes PUTAWAY_DONE when everything received is stored.
     */
    @Retryable(includes = {ConcurrencyFailureException.class, DataIntegrityViolationException.class},
            maxRetries = 1, delay = 50)
    @Transactional
    public InboundOrderResponse putaway(Long id, PutawayRequest request) {
        InboundOrder order = lockedOrder(id);
        requireStatus(order, InboundStatus.RECEIVED, "put away");

        for (PutawayEntryRequest entry : request.entries()) {
            InboundOrderLine line = findLine(order, entry.lineId());
            if (entry.quantity() > line.getPutawayRemaining()) {
                throw new BusinessRuleException("Line " + line.getId() + ": cannot put away " + entry.quantity()
                        + ", only " + line.getPutawayRemaining() + " left to store");
            }
            Location destination = requireUsableLocation(order, entry.locationId(), LocationType.STORAGE);
            stockService.move(line.getProduct(), order.getReceivingLocation(), destination,
                    entry.quantity(), MovementType.PUTAWAY, order.getOrderNo());
            line.setPutawayQty(line.getPutawayQty() + entry.quantity());
        }

        if (order.getLines().stream().allMatch(line -> line.getPutawayRemaining() == 0)) {
            order.setStatus(InboundStatus.PUTAWAY_DONE);
            log.info("Inbound order {} fully put away", order.getOrderNo());
        }
        orderRepository.flush();
        return mapper.toResponse(order);
    }

    // ------------------------------------------------------------ helpers

    private InboundOrder lockedOrder(Long id) {
        return orderRepository.findWithLockById(id).orElseThrow(() -> orderNotFound(id));
    }

    private NotFoundException orderNotFound(Long id) {
        return new NotFoundException("Inbound order not found: " + id);
    }

    /** Rule 8: invalid status transitions are rejected. */
    private void requireStatus(InboundOrder order, InboundStatus expected, String action) {
        if (order.getStatus() != expected) {
            throw new BusinessRuleException("Cannot " + action + " inbound order " + order.getOrderNo()
                    + ": status is " + order.getStatus() + ", expected " + expected);
        }
    }

    private InboundOrderLine findLine(InboundOrder order, Long lineId) {
        return order.getLines().stream()
                .filter(line -> line.getId().equals(lineId))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "Line " + lineId + " does not belong to order " + order.getOrderNo()));
    }

    /** The location must be active, of the right type, and inside the order's warehouse. */
    private Location requireUsableLocation(InboundOrder order, Long locationId, LocationType requiredType) {
        Location location = locationRepository.findById(locationId)
                .orElseThrow(() -> new NotFoundException("Location not found: " + locationId));
        if (!location.getWarehouse().getId().equals(order.getWarehouse().getId())) {
            throw new BusinessRuleException("Location " + location.getCode()
                    + " is not in warehouse " + order.getWarehouse().getCode());
        }
        if (location.getType() != requiredType) {
            throw new BusinessRuleException("Location " + location.getCode()
                    + " is of type " + location.getType() + ", expected " + requiredType);
        }
        if (!location.isActive()) {
            throw new BusinessRuleException("Location " + location.getCode() + " is inactive");
        }
        return location;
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
