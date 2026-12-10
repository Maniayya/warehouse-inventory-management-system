package com.maniayya.wms.product;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.product.dto.ProductRequest;
import com.maniayya.wms.product.entity.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock ProductRepository productRepository;
    @Mock InventoryRepository inventoryRepository;

    private ProductService service;
    private Product widget;

    @BeforeEach
    void setUp() {
        service = new ProductService(productRepository, new ProductMapper(), inventoryRepository);
        widget = new Product();
        widget.setSku("WIDGET");
        widget.setName("Widget");
        widget.setUnitOfMeasure("EA");
        widget.setUnitPrice(BigDecimal.ONE);
        ReflectionTestUtils.setField(widget, "id", 5L);
    }

    private ProductRequest request(String sku, Boolean active) {
        return new ProductRequest(sku, "Widget", null, "Parts", "EA", 5, new BigDecimal("2.50"), active);
    }

    @Test
    void createSavesWithAnUpperCaseSku() {
        var response = service.create(request("widget", null));

        assertThat(response.sku()).isEqualTo("WIDGET");
        assertThat(response.unitPrice()).isEqualByComparingTo("2.50");
        verify(productRepository).save(any());
    }

    @Test
    void duplicateSkuIsAConflict() {
        when(productRepository.existsBySku("WIDGET")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("WIDGET", null))).isInstanceOf(ConflictException.class);
        verify(productRepository, never()).save(any());
    }

    @Test
    void updateRefusesAnotherProductsSku() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));
        when(productRepository.existsBySkuAndIdNot("GADGET", 5L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(5L, request("GADGET", null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void updateChangesTheFields() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        assertThat(service.update(5L, request("WIDGET", true)).category()).isEqualTo("Parts");
    }

    @Test
    void cannotBeDeactivatedWhileThereIsStock() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));
        when(inventoryRepository.existsByProductIdAndQuantityOnHandGreaterThan(5L, 0)).thenReturn(true);

        assertThatThrownBy(() -> service.deactivate(5L)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(5L, request("WIDGET", false)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(widget.isActive()).isTrue();
    }

    @Test
    void productWithoutStockCanBeDeactivated() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(widget));

        service.deactivate(5L);

        assertThat(widget.isActive()).isFalse();
    }

    @Test
    void unknownIdIsNotFound() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void searchReturnsAPage() {
        when(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(widget), PageRequest.of(0, 20), 1));

        assertThat(service.search("wid", null, null, true, PageRequest.of(0, 20)).content()).hasSize(1);
    }
}
