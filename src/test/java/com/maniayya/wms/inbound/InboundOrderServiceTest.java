package com.maniayya.wms.inbound;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inbound.dto.InboundLineRequest;
import com.maniayya.wms.inbound.dto.InboundOrderRequest;
import com.maniayya.wms.inbound.dto.InboundOrderResponse;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Rules 3 and 8 for inbound orders: where stock goes, and which status changes are allowed. */
@ExtendWith(MockitoExtension.class)
class InboundOrderServiceTest {

    @Mock InboundOrderRepository orderRepository;
    @Mock WarehouseRepository warehouseRepository;
    @Mock ProductRepository productRepository;
    @Mock LocationRepository locationRepository;
    @Mock StockService stockService;
    @Spy InboundOrderMapper mapper;

    private InboundOrderService service;
    private Warehouse warehouse;
    private Location receiving;
    private Location storage;
    private Product widget;
    private Product gadget;
    private InboundOrder order;

    @BeforeEach
    void setUp() {
        service = new InboundOrderService(orderRepository, warehouseRepository, productRepository,
                locationRepository, stockService, mapper);

        warehouse = new Warehouse();
        warehouse.setCode("CHN-DC");
        ReflectionTestUtils.setField(warehouse, "id", 1L);
        receiving = location(10L, "RCV-01", LocationType.RECEIVING, warehouse);
        storage = location(20L, "A-01-01", LocationType.STORAGE, warehouse);
        widget = product(5L, "WIDGET");
        gadget = product(6L, "GADGET");

        order = new InboundOrder();
        order.setOrderNo("IB-TEST");
        order.setWarehouse(warehouse);
        ReflectionTestUtils.setField(order, "id", 99L);
        order.addLine(line(100L, widget, 10));
        order.addLine(line(101L, gadget, 4));
    }

    // ------------------------------------------------------------ create

    @Test
    void createBuildsOrderInCreatedStatusWithGeneratedNumber() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        InboundOrderResponse response = service.create(new InboundOrderRequest(
                1L, "Acme", null, null, List.of(new InboundLineRequest(5L, 10))));

        assertThat(response.status()).isEqualTo(InboundStatus.CREATED);
        assertThat(response.orderNo()).startsWith("IB-");
        assertThat(response.lines()).hasSize(1);
        verify(orderRepository).save(any(InboundOrder.class));
    }

    @Test
    void createRejectsSameProductTwice() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        assertThatThrownBy(() -> service.create(new InboundOrderRequest(1L, "Acme", null, null,
                List.of(new InboundLineRequest(5L, 1), new InboundLineRequest(5L, 2)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("more than one line");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void createRejectsInactiveWarehouse() {
        warehouse.setActive(false);
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));

        assertThatThrownBy(() -> service.create(new InboundOrderRequest(1L, "Acme", null, null,
                List.of(new InboundLineRequest(5L, 1)))))
                .isInstanceOf(BusinessRuleException.class);
    }

    // ------------------------------------------------------------ receive

    @Test
    void receiveWithoutLinesReceivesEverythingIntoReceivingLocation() {
        givenOrderAndLocation(receiving);

        InboundOrderResponse response = service.receive(99L, new ReceiveRequest(10L, null));

        assertThat(response.status()).isEqualTo(InboundStatus.RECEIVED);
        assertThat(order.getReceivingLocation()).isSameAs(receiving);
        verify(stockService).receive(widget, receiving, 10, "IB-TEST");
        verify(stockService).receive(gadget, receiving, 4, "IB-TEST");
        assertThat(order.getLines()).extracting(InboundOrderLine::getReceivedQty).containsExactly(10, 4);
    }

    @Test
    void receiveCanBeShort() {
        givenOrderAndLocation(receiving);

        service.receive(99L, new ReceiveRequest(10L, List.of(new ReceiveLineRequest(100L, 7))));

        verify(stockService).receive(widget, receiving, 7, "IB-TEST");
        verify(stockService, never()).receive(org.mockito.ArgumentMatchers.eq(gadget), any(), anyInt(), any());
        assertThat(order.getLines()).extracting(InboundOrderLine::getReceivedQty).containsExactly(7, 0);
    }

    @Test
    void receiveMoreThanExpectedIsRejected() {
        givenOrderAndLocation(receiving);

        assertThatThrownBy(() -> service.receive(99L,
                new ReceiveRequest(10L, List.of(new ReceiveLineRequest(100L, 11)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("only 10 expected");
        verifyNoInteractions(stockService);
    }

    @Test
    void receiveOfZeroInEveryLineIsRejected() {
        givenOrderAndLocation(receiving);

        assertThatThrownBy(() -> service.receive(99L,
                new ReceiveRequest(10L, List.of(new ReceiveLineRequest(100L, 0)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Nothing to receive");
    }

    @Test
    void receiveIntoNonReceivingLocationIsRejected() {
        givenOrderAndLocation(storage);

        assertThatThrownBy(() -> service.receive(99L, new ReceiveRequest(20L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("expected RECEIVING");
        verifyNoInteractions(stockService);
    }

    @Test
    void receiveIntoOtherWarehouseIsRejected() {
        Warehouse other = new Warehouse();
        other.setCode("BLR-DC");
        ReflectionTestUtils.setField(other, "id", 2L);
        givenOrderAndLocation(location(30L, "RCV-X", LocationType.RECEIVING, other));

        assertThatThrownBy(() -> service.receive(99L, new ReceiveRequest(30L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not in warehouse");
    }

    @Test
    void receiveTwiceIsRejected() {
        order.setStatus(InboundStatus.RECEIVED);
        when(orderRepository.findWithLockById(99L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.receive(99L, new ReceiveRequest(10L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is RECEIVED");
        verifyNoInteractions(stockService);
    }

    // ------------------------------------------------------------ putaway

    @Test
    void putawayBeforeReceivingIsRejected() {
        when(orderRepository.findWithLockById(99L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.putaway(99L, putaway(100L, 20L, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is CREATED");
    }

    @Test
    void putawayMovesStockFromReceivingToStorage() {
        givenReceivedOrder(10, 4);
        when(locationRepository.findById(20L)).thenReturn(Optional.of(storage));

        InboundOrderResponse response = service.putaway(99L, putaway(100L, 20L, 6));

        verify(stockService).move(widget, receiving, storage, 6, MovementType.PUTAWAY, "IB-TEST");
        assertThat(order.getLines().get(0).getPutawayQty()).isEqualTo(6);
        assertThat(response.status()).isEqualTo(InboundStatus.RECEIVED);   // not everything is stored yet
    }

    @Test
    void putawayOfEverythingReceivedCompletesTheOrder() {
        givenReceivedOrder(10, 4);
        when(locationRepository.findById(20L)).thenReturn(Optional.of(storage));

        InboundOrderResponse response = service.putaway(99L, new PutawayRequest(List.of(
                new PutawayEntryRequest(100L, 20L, 10),
                new PutawayEntryRequest(101L, 20L, 4))));

        assertThat(response.status()).isEqualTo(InboundStatus.PUTAWAY_DONE);
    }

    @Test
    void shortReceiptIsCompleteOnceWhatWasReceivedIsStored() {
        givenReceivedOrder(7, 0);
        when(locationRepository.findById(20L)).thenReturn(Optional.of(storage));

        InboundOrderResponse response = service.putaway(99L, putaway(100L, 20L, 7));

        assertThat(response.status()).isEqualTo(InboundStatus.PUTAWAY_DONE);
    }

    @Test
    void putawayOfMoreThanReceivedIsRejected() {
        givenReceivedOrder(10, 4);

        assertThatThrownBy(() -> service.putaway(99L, putaway(100L, 20L, 11)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("only 10 left to store");
        verifyNoInteractions(stockService);
    }

    @Test
    void putawayIntoNonStorageLocationIsRejected() {
        givenReceivedOrder(10, 4);
        Location picking = location(21L, "PCK-01", LocationType.PICKING, warehouse);
        when(locationRepository.findById(21L)).thenReturn(Optional.of(picking));

        assertThatThrownBy(() -> service.putaway(99L, putaway(100L, 21L, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("expected STORAGE");
    }

    @Test
    void putawayAfterCompletionIsRejected() {
        order.setStatus(InboundStatus.PUTAWAY_DONE);
        when(orderRepository.findWithLockById(99L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.putaway(99L, putaway(100L, 20L, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status is PUTAWAY_DONE");
    }

    @Test
    void putawayOfLineFromAnotherOrderIsRejected() {
        givenReceivedOrder(10, 4);

        assertThatThrownBy(() -> service.putaway(99L, putaway(555L, 20L, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("does not belong");
    }

    // ------------------------------------------------------------ helpers

    private void givenOrderAndLocation(Location location) {
        when(orderRepository.findWithLockById(99L)).thenReturn(Optional.of(order));
        when(locationRepository.findById(location.getId())).thenReturn(Optional.of(location));
    }

    private void givenReceivedOrder(int widgetReceived, int gadgetReceived) {
        order.setStatus(InboundStatus.RECEIVED);
        order.setReceivingLocation(receiving);
        order.getLines().get(0).setReceivedQty(widgetReceived);
        order.getLines().get(1).setReceivedQty(gadgetReceived);
        when(orderRepository.findWithLockById(99L)).thenReturn(Optional.of(order));
    }

    private PutawayRequest putaway(Long lineId, Long locationId, int quantity) {
        return new PutawayRequest(List.of(new PutawayEntryRequest(lineId, locationId, quantity)));
    }

    private InboundOrderLine line(Long id, Product product, int expected) {
        InboundOrderLine line = new InboundOrderLine();
        ReflectionTestUtils.setField(line, "id", id);
        line.setProduct(product);
        line.setExpectedQty(expected);
        return line;
    }

    private Product product(Long id, String sku) {
        Product product = new Product();
        product.setSku(sku);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private Location location(Long id, String code, LocationType type, Warehouse warehouse) {
        Location location = new Location();
        location.setCode(code);
        location.setType(type);
        location.setWarehouse(warehouse);
        ReflectionTestUtils.setField(location, "id", id);
        return location;
    }
}
