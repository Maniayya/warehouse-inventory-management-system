package com.maniayya.wms.inventory;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.dto.TransferRequest;
import com.maniayya.wms.inventory.entity.Inventory;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests: no Spring and no database, the repositories are mocks. */
@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock InventoryRepository inventoryRepository;
    @Mock StockMovementRepository movementRepository;
    @Mock ProductRepository productRepository;
    @Mock LocationRepository locationRepository;
    @Spy InventoryMapper inventoryMapper;

    private InventoryService service;
    private Product product;
    private Location from;
    private Location to;

    @BeforeEach
    void setUp() {
        service = new InventoryService(inventoryRepository, movementRepository,
                productRepository, locationRepository, inventoryMapper);

        product = new Product();
        product.setSku("AB-100");
        ReflectionTestUtils.setField(product, "id", 1L);
        Warehouse warehouse = new Warehouse();
        from = location(10L, "A-01", warehouse);
        to = location(20L, "B-01", warehouse);
    }

    @Test
    void transferMovesStockAndWritesMovement() {
        Inventory source = stock(from, 100);
        Inventory destination = stock(to, 5);
        givenProductAndLocations();
        givenStock(source, destination);
        when(movementRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        service.transfer(request(30));

        assertThat(source.getQuantityOnHand()).isEqualTo(70);
        assertThat(destination.getQuantityOnHand()).isEqualTo(35);
        ArgumentCaptor<StockMovement> movement = ArgumentCaptor.forClass(StockMovement.class);
        verify(movementRepository).save(movement.capture());
        assertThat(movement.getValue().getType()).isEqualTo(MovementType.TRANSFER);
        assertThat(movement.getValue().getQuantity()).isEqualTo(30);
        assertThat(movement.getValue().getFromLocation()).isSameAs(from);
        assertThat(movement.getValue().getToLocation()).isSameAs(to);
    }

    @Test
    void transferOfMoreThanAvailableIsRejected() {
        Inventory source = stock(from, 10);
        givenProductAndLocations();
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.transfer(request(11)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("available 10");

        assertThat(source.getQuantityOnHand()).isEqualTo(10);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void reservedStockCannotBeTransferred() {
        Inventory source = stock(from, 10);
        ReflectionTestUtils.setField(source, "quantityReserved", 8);
        givenProductAndLocations();
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.transfer(request(3)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("available 2");
    }

    @Test
    void transferFromLocationWithoutStockIsRejected() {
        givenProductAndLocations();
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(request(1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("No stock");
    }

    @Test
    void transferToSameLocationIsRejected() {
        assertThatThrownBy(() -> service.transfer(new TransferRequest(1L, 10L, 10L, 1, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void transferIntoInactiveLocationIsRejected() {
        to.setActive(false);
        givenProductAndLocations();

        assertThatThrownBy(() -> service.transfer(request(1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
    }

    private void givenProductAndLocations() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(locationRepository.findById(10L)).thenReturn(Optional.of(from));
        when(locationRepository.findById(20L)).thenReturn(Optional.of(to));
    }

    private void givenStock(Inventory source, Inventory destination) {
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));
        when(inventoryRepository.findByProductIdAndLocationId(1L, 20L)).thenReturn(Optional.of(destination));
    }

    private TransferRequest request(int quantity) {
        return new TransferRequest(1L, 10L, 20L, quantity, "TR-1");
    }

    private Inventory stock(Location location, int quantity) {
        Inventory inventory = new Inventory(product, location);
        inventory.add(quantity);
        return inventory;
    }

    private Location location(Long id, String code, Warehouse warehouse) {
        Location location = new Location();
        location.setCode(code);
        location.setWarehouse(warehouse);
        ReflectionTestUtils.setField(location, "id", id);
        return location;
    }
}
