package com.maniayya.wms.warehouse;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.warehouse.dto.WarehouseRequest;
import com.maniayya.wms.warehouse.entity.Warehouse;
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

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock WarehouseRepository warehouseRepository;
    @Mock InventoryRepository inventoryRepository;

    private WarehouseService service;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        service = new WarehouseService(warehouseRepository, new WarehouseMapper(), inventoryRepository);
        warehouse = new Warehouse();
        warehouse.setCode("CHN");
        warehouse.setName("Chennai");
        ReflectionTestUtils.setField(warehouse, "id", 1L);
    }

    @Test
    void createSavesWithAnUpperCaseCode() {
        var response = service.create(new WarehouseRequest("chn", "Chennai", null, null));

        assertThat(response.code()).isEqualTo("CHN");
        assertThat(response.active()).isTrue();
        verify(warehouseRepository).save(any());
    }

    @Test
    void duplicateCodeIsAConflict() {
        when(warehouseRepository.existsByCode("CHN")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new WarehouseRequest("CHN", "Again", null, null)))
                .isInstanceOf(ConflictException.class);
        verify(warehouseRepository, never()).save(any());
    }

    @Test
    void updateChangesTheFields() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));

        var response = service.update(1L, new WarehouseRequest("CHN", "Chennai DC", "OMR", true));

        assertThat(response.name()).isEqualTo("Chennai DC");
        assertThat(response.address()).isEqualTo("OMR");
    }

    @Test
    void updateToAnotherWarehousesCodeIsAConflict() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(warehouseRepository.existsByCodeAndIdNot("MUM", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, new WarehouseRequest("MUM", "x", null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void cannotBeDeactivatedWhileItHoldsStock() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));
        when(inventoryRepository.existsByLocationWarehouseIdAndQuantityOnHandGreaterThan(1L, 0)).thenReturn(true);

        assertThatThrownBy(() -> service.deactivate(1L)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(1L, new WarehouseRequest("CHN", "x", null, false)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(warehouse.isActive()).isTrue();
    }

    @Test
    void emptyWarehouseCanBeDeactivated() {
        when(warehouseRepository.findById(1L)).thenReturn(Optional.of(warehouse));

        service.deactivate(1L);

        assertThat(warehouse.isActive()).isFalse();
    }

    @Test
    void unknownIdIsNotFound() {
        when(warehouseRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void searchReturnsAPage() {
        when(warehouseRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(warehouse), PageRequest.of(0, 20), 1));

        var page = service.search("ch", null, true, PageRequest.of(0, 20));

        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1);
    }
}
