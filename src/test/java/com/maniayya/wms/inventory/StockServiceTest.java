package com.maniayya.wms.inventory;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Business rules 1 and 2: stock never goes negative, every change is logged. */
@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock InventoryRepository inventoryRepository;
    @Mock StockMovementRepository movementRepository;

    private StockService service;
    private Product product;
    private Location from;
    private Location to;

    @BeforeEach
    void setUp() {
        service = new StockService(inventoryRepository, movementRepository);
        product = new Product();
        product.setSku("AB-100");
        ReflectionTestUtils.setField(product, "id", 1L);
        from = location(10L, "A-01");
        to = location(20L, "B-01");
    }

    @Test
    void moveTransfersStockAndWritesMovement() {
        Inventory source = stock(from, 100);
        Inventory destination = stock(to, 5);
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));
        when(inventoryRepository.findByProductIdAndLocationId(1L, 20L)).thenReturn(Optional.of(destination));

        service.move(product, from, to, 30, MovementType.PUTAWAY, "IB-1");

        assertThat(source.getQuantityOnHand()).isEqualTo(70);
        assertThat(destination.getQuantityOnHand()).isEqualTo(35);
        StockMovement movement = savedMovement();
        assertThat(movement.getType()).isEqualTo(MovementType.PUTAWAY);
        assertThat(movement.getQuantity()).isEqualTo(30);
        assertThat(movement.getFromLocation()).isSameAs(from);
        assertThat(movement.getToLocation()).isSameAs(to);
        assertThat(movement.getReferenceNo()).isEqualTo("IB-1");
    }

    @Test
    void moveCreatesInventoryRowForNewDestination() {
        Inventory source = stock(from, 10);
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));
        when(inventoryRepository.findByProductIdAndLocationId(1L, 20L)).thenReturn(Optional.empty());
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(call -> call.getArgument(0));

        service.move(product, from, to, 4, MovementType.TRANSFER, null);

        ArgumentCaptor<Inventory> created = ArgumentCaptor.forClass(Inventory.class);
        verify(inventoryRepository).save(created.capture());
        assertThat(created.getValue().getLocation()).isSameAs(to);
        assertThat(created.getValue().getQuantityOnHand()).isEqualTo(4);
    }

    @Test
    void moveOfMoreThanAvailableIsRejectedAndNothingIsLogged() {
        Inventory source = stock(from, 10);
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.move(product, from, to, 11, MovementType.TRANSFER, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("available 10");

        assertThat(source.getQuantityOnHand()).isEqualTo(10);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void reservedStockCannotBeMoved() {
        Inventory source = stock(from, 10);
        ReflectionTestUtils.setField(source, "quantityReserved", 8);
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.move(product, from, to, 3, MovementType.TRANSFER, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("available 2");
    }

    @Test
    void moveFromLocationWithoutStockIsRejected() {
        when(inventoryRepository.findByProductIdAndLocationId(1L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.move(product, from, to, 1, MovementType.TRANSFER, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("No stock");
    }

    @Test
    void receiveAddsStockAndWritesReceiptWithoutSourceLocation() {
        Inventory existing = stock(to, 5);
        when(inventoryRepository.findByProductIdAndLocationId(1L, 20L)).thenReturn(Optional.of(existing));

        service.receive(product, to, 12, "IB-1");

        assertThat(existing.getQuantityOnHand()).isEqualTo(17);
        StockMovement movement = savedMovement();
        assertThat(movement.getType()).isEqualTo(MovementType.RECEIPT);
        assertThat(movement.getFromLocation()).isNull();
        assertThat(movement.getToLocation()).isSameAs(to);
    }

    private StockMovement savedMovement() {
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movementRepository).save(captor.capture());
        return captor.getValue();
    }

    private Inventory stock(Location location, int quantity) {
        Inventory inventory = new Inventory(product, location);
        inventory.add(quantity);
        return inventory;
    }

    private Location location(Long id, String code) {
        Location location = new Location();
        location.setCode(code);
        ReflectionTestUtils.setField(location, "id", id);
        return location;
    }
}
