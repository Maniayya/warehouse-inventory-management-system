package com.maniayya.wms.inventory;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.dto.TransferRequest;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.ProductRepository;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.LocationRepository;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Checks what transfer validates before it hands over to StockService. */
@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock InventoryRepository inventoryRepository;
    @Mock StockService stockService;
    @Mock ProductRepository productRepository;
    @Mock LocationRepository locationRepository;
    @Spy InventoryMapper inventoryMapper;

    private InventoryService service;
    private Product product;
    private Location from;
    private Location to;

    @BeforeEach
    void setUp() {
        service = new InventoryService(inventoryRepository, stockService,
                productRepository, locationRepository, inventoryMapper);
        product = new Product();
        product.setSku("AB-100");
        ReflectionTestUtils.setField(product, "id", 1L);
        Warehouse warehouse = new Warehouse();
        from = location(10L, "A-01", warehouse);
        to = location(20L, "B-01", warehouse);
    }

    @Test
    void transferDelegatesToStockServiceAsTransfer() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(locationRepository.findById(10L)).thenReturn(Optional.of(from));
        when(locationRepository.findById(20L)).thenReturn(Optional.of(to));
        when(stockService.move(any(), any(), any(), anyInt(), any(), any())).thenReturn(
                StockMovement.builder().product(product).fromLocation(from).toLocation(to)
                        .quantity(5).type(MovementType.TRANSFER).build());

        service.transfer(new TransferRequest(1L, 10L, 20L, 5, "TR-1"));

        verify(stockService).move(product, from, to, 5, MovementType.TRANSFER, "TR-1");
    }

    @Test
    void transferToSameLocationIsRejected() {
        assertThatThrownBy(() -> service.transfer(new TransferRequest(1L, 10L, 10L, 1, null)))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(stockService);
    }

    @Test
    void transferIntoInactiveLocationIsRejected() {
        to.setActive(false);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(locationRepository.findById(10L)).thenReturn(Optional.of(from));
        when(locationRepository.findById(20L)).thenReturn(Optional.of(to));

        assertThatThrownBy(() -> service.transfer(new TransferRequest(1L, 10L, 20L, 1, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(stockService, never()).move(any(), any(), any(), eq(1), any(), any());
    }

    @Test
    void transferOfUnknownProductIsNotFound() {
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(new TransferRequest(1L, 10L, 20L, 1, null)))
                .isInstanceOf(NotFoundException.class);
    }

    private Location location(Long id, String code, Warehouse warehouse) {
        Location location = new Location();
        location.setCode(code);
        location.setWarehouse(warehouse);
        ReflectionTestUtils.setField(location, "id", id);
        return location;
    }
}
