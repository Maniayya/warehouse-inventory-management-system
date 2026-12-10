package com.maniayya.wms.inventory;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The quantity rules that live inside the Inventory entity itself. */
class InventoryTest {

    private Inventory inventory;

    @BeforeEach
    void setUp() {
        Product product = new Product();
        product.setSku("AB-100");
        Location location = new Location();
        location.setCode("A-01");
        inventory = new Inventory(product, location);
        inventory.add(10);
    }

    @Test
    void availableIsOnHandMinusReserved() {
        inventory.reserve(4);

        assertThat(inventory.getQuantityOnHand()).isEqualTo(10);
        assertThat(inventory.getQuantityReserved()).isEqualTo(4);
        assertThat(inventory.getQuantityAvailable()).isEqualTo(6);
    }

    @Test
    void cannotReserveMoreThanAvailable() {
        inventory.reserve(8);

        assertThatThrownBy(() -> inventory.reserve(3))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("only 2 available");
        assertThat(inventory.getQuantityReserved()).isEqualTo(8);
    }

    @Test
    void cannotRemoveReservedStock() {
        inventory.reserve(8);

        assertThatThrownBy(() -> inventory.remove(3)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void releaseGivesTheReservationBack() {
        inventory.reserve(8);

        inventory.release(5);

        assertThat(inventory.getQuantityReserved()).isEqualTo(3);
        assertThat(inventory.getQuantityOnHand()).isEqualTo(10);
    }

    @Test
    void cannotReleaseMoreThanReserved() {
        inventory.reserve(2);

        assertThatThrownBy(() -> inventory.release(3)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void pickReducesReservedAndOnHand() {
        inventory.reserve(6);

        inventory.pick(6);

        assertThat(inventory.getQuantityOnHand()).isEqualTo(4);
        assertThat(inventory.getQuantityReserved()).isZero();
        assertThat(inventory.getQuantityAvailable()).isEqualTo(4);
    }

    @Test
    void cannotPickMoreThanReserved() {
        inventory.reserve(2);

        assertThatThrownBy(() -> inventory.pick(3)).isInstanceOf(BusinessRuleException.class);
        assertThat(inventory.getQuantityOnHand()).isEqualTo(10);
    }

    @Test
    void quantitiesMustBePositive() {
        assertThatThrownBy(() -> inventory.reserve(0)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> inventory.add(-1)).isInstanceOf(BusinessRuleException.class);
    }
}
