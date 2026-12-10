package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.entity.MovementType;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.entity.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** The filters themselves run against a real database in the integration tests. */
@ExtendWith(MockitoExtension.class)
class StockMovementServiceTest {

    @Mock StockMovementRepository movementRepository;

    @Test
    void searchMapsMovementsToResponses() {
        Product product = new Product();
        product.setSku("WIDGET");
        StockMovement movement = StockMovement.builder()
                .product(product).type(MovementType.RECEIPT).quantity(5).referenceNo("IB-1").build();
        when(movementRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(movement), PageRequest.of(0, 20), 1));
        var service = new StockMovementService(movementRepository, new InventoryMapper());

        var page = service.search(1L, MovementType.RECEIPT, Instant.EPOCH, Instant.now(), PageRequest.of(0, 20));

        assertThat(page.content()).singleElement().satisfies(response -> {
            assertThat(response.sku()).isEqualTo("WIDGET");
            assertThat(response.quantity()).isEqualTo(5);
        });
    }
}
