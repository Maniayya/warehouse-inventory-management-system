package com.maniayya.wms.outbound;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.Reservation;
import com.maniayya.wms.inventory.StockService;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.outbound.dto.OutboundLineRequest;
import com.maniayya.wms.outbound.dto.OutboundOrderRequest;
import com.maniayya.wms.outbound.dto.OutboundOrderResponse;
import com.maniayya.wms.outbound.entity.OutboundAllocation;
import com.maniayya.wms.outbound.entity.OutboundOrder;
import com.maniayya.wms.outbound.entity.OutboundOrderLine;
import com.maniayya.wms.outbound.entity.OutboundStatus;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.WarehouseRepository;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Rules 4, 5 and 8 for outbound orders: reserve, pick, ship, cancel, and the allowed status changes. */
@ExtendWith(MockitoExtension.class)
class OutboundOrderServiceTest {

    @Mock OutboundOrderRepository orderRepository;
    @Mock WarehouseRepository warehouseRepository;
    @Mock ProductRepository productRepository;
    @Mock StockService stockService;
    @Spy OutboundOrderMapper mapper;

    private OutboundOrderService service;
    private Warehouse warehouse;
    private Product widget;
    private Product gadget;
    private Inventory widgetRow;
    private Inventory gadgetRow;
    private OutboundOrder order;

    @BeforeEach
    void setUp() {
        service = new OutboundOrderService(orderRepository, warehouseRepository, productRepository,
                stockService, mapper);

        warehouse = new Warehouse();
        warehouse.setCode("CHN-DC");
        ReflectionTestUtils.setField(warehouse, "id", 1L);
        widget = product(5L, "WIDGET");
        gadget = product(6L, "GADGET");
        Location binA = location(10L, "A-01");
        Location binB = location(11L, "B-01");
        widgetRow = new Inventory(widget, binA);
        gadgetRow = new Inventory(gadget, binB);

        order = new OutboundOrder();
        order.setOrderNo("SO-TEST");
        order.setWarehouse(warehouse);
        ReflectionTestUtils.setField(order, "id", 77L);
        order.addLine(line(200L, widget, 10));
        order.addLine(line(201L, gadget, 3));
        // not every test loads the order, so this stub is allowed to go unused
        lenient().when(orderRepository.findWithLockById(77L)).thenReturn(Optional.of(order));
    }

    // ------------------------------------------------------------ create

    @Test
    void createBuildsOrderInCreatedStatus() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        OutboundOrderResponse response = service.create(new OutboundOrderRequest(
                1L, "Customer", "Chennai", List.of(new OutboundLineRequest(5L, 10))));

        assertThat(response.status()).isEqualTo(OutboundStatus.CREATED);
        assertThat(response.orderNo()).startsWith("SO-");
        assertThat(response.lines()).hasSize(1);
        verify(orderRepository).save(any(OutboundOrder.class));
    }

    @Test
    void createRejectsSameProductTwice() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        assertThatThrownBy(() -> service.create(new OutboundOrderRequest(1L, "Customer", null,
                List.of(new OutboundLineRequest(5L, 1), new OutboundLineRequest(5L, 2)))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createRejectsInactiveProduct() {
        widget.setActive(false);
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        assertThatThrownBy(() -> service.create(new OutboundOrderRequest(1L, "Customer", null,
                List.of(new OutboundLineRequest(5L, 1)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
    }

    // ------------------------------------------------------------ allocate

    @Test
    void allocateReservesEveryLineAndRecordsWhereFromAsAllocations() {
        Inventory secondWidgetRow = new Inventory(widget, location(12L, "A-02"));
        when(stockService.reserveFifo(widget, 1L, 10)).thenReturn(
                List.of(new Reservation(widgetRow, 6), new Reservation(secondWidgetRow, 4)));
        when(stockService.reserveFifo(gadget, 1L, 3)).thenReturn(List.of(new Reservation(gadgetRow, 3)));

        OutboundOrderResponse response = service.allocate(77L);

        assertThat(response.status()).isEqualTo(OutboundStatus.ALLOCATED);
        OutboundOrderLine widgetLine = order.getLines().get(0);
        assertThat(widgetLine.getAllocatedQty()).isEqualTo(10);
        assertThat(widgetLine.getAllocations()).extracting(OutboundAllocation::getQuantity).containsExactly(6, 4);
        assertThat(order.getLines().get(1).getAllocatedQty()).isEqualTo(3);
        assertThat(response.lines().get(0).allocations()).extracting("locationCode").containsExactly("A-01", "A-02");
    }

    @Test
    void allocateFailsWhenStockIsShortAndOrderStaysCreated() {
        when(stockService.reserveFifo(widget, 1L, 10)).thenThrow(new BusinessRuleException("Not enough stock"));

        assertThatThrownBy(() -> service.allocate(77L)).isInstanceOf(BusinessRuleException.class);

        assertThat(order.getStatus()).isEqualTo(OutboundStatus.CREATED);
    }

    @Test
    void allocateTwiceIsRejected() {
        order.setStatus(OutboundStatus.ALLOCATED);

        assertThatThrownBy(() -> service.allocate(77L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is ALLOCATED");
        verifyNoInteractions(stockService);
    }

    // ------------------------------------------------------------ pick

    @Test
    void pickTakesEveryAllocationOutOfStock() {
        givenAllocatedOrder();

        OutboundOrderResponse response = service.pick(77L);

        assertThat(response.status()).isEqualTo(OutboundStatus.PICKED);
        verify(stockService).pick(widgetRow, 10, "SO-TEST");
        verify(stockService).pick(gadgetRow, 3, "SO-TEST");
        assertThat(order.getLines()).extracting(OutboundOrderLine::getPickedQty).containsExactly(10, 3);
    }

    @Test
    void pickBeforeAllocationIsRejected() {
        assertThatThrownBy(() -> service.pick(77L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is CREATED");
        verifyNoInteractions(stockService);
    }

    // ------------------------------------------------------------ ship

    @Test
    void shipClosesAPickedOrder() {
        order.setStatus(OutboundStatus.PICKED);

        OutboundOrderResponse response = service.ship(77L);

        assertThat(response.status()).isEqualTo(OutboundStatus.SHIPPED);
        assertThat(order.getShippedAt()).isNotNull();
    }

    @Test
    void cannotShipAnOrderThatIsNotPicked() {
        for (OutboundStatus status : List.of(OutboundStatus.CREATED, OutboundStatus.ALLOCATED,
                OutboundStatus.SHIPPED, OutboundStatus.CANCELLED)) {
            order.setStatus(status);
            assertThatThrownBy(() -> service.ship(77L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("status is " + status);
        }
        assertThat(order.getShippedAt()).isNull();
    }

    // ------------------------------------------------------------ cancel

    @Test
    void cancelReleasesEveryReservation() {
        givenAllocatedOrder();

        OutboundOrderResponse response = service.cancel(77L);

        assertThat(response.status()).isEqualTo(OutboundStatus.CANCELLED);
        verify(stockService).release(widgetRow, 10);
        verify(stockService).release(gadgetRow, 3);
        assertThat(order.getLines()).allSatisfy(line -> {
            assertThat(line.getAllocations()).isEmpty();
            assertThat(line.getAllocatedQty()).isZero();
        });
    }

    @Test
    void cancelOfAnOrderWithoutReservationsReleasesNothing() {
        service.cancel(77L);

        assertThat(order.getStatus()).isEqualTo(OutboundStatus.CANCELLED);
        verify(stockService, never()).release(any(), anyInt());
    }

    @Test
    void cannotCancelAfterPickingOrShippingOrCancelling() {
        for (OutboundStatus status : List.of(OutboundStatus.PICKED, OutboundStatus.SHIPPED, OutboundStatus.CANCELLED)) {
            order.setStatus(status);
            assertThatThrownBy(() -> service.cancel(77L)).isInstanceOf(BusinessRuleException.class);
        }
        verifyNoInteractions(stockService);
    }

    // ------------------------------------------------------------ helpers

    private void givenAllocatedOrder() {
        order.setStatus(OutboundStatus.ALLOCATED);
        allocate(order.getLines().get(0), widgetRow, 10);
        allocate(order.getLines().get(1), gadgetRow, 3);
    }

    private void allocate(OutboundOrderLine line, Inventory row, int quantity) {
        OutboundAllocation allocation = new OutboundAllocation();
        allocation.setInventory(row);
        allocation.setQuantity(quantity);
        line.addAllocation(allocation);
        line.setAllocatedQty(quantity);
    }

    private OutboundOrderLine line(Long id, Product product, int ordered) {
        OutboundOrderLine line = new OutboundOrderLine();
        ReflectionTestUtils.setField(line, "id", id);
        line.setProduct(product);
        line.setOrderedQty(ordered);
        return line;
    }

    private Product product(Long id, String sku) {
        Product product = new Product();
        product.setSku(sku);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private Location location(Long id, String code) {
        Location location = new Location();
        location.setCode(code);
        location.setWarehouse(warehouse);
        ReflectionTestUtils.setField(location, "id", id);
        return location;
    }
}
