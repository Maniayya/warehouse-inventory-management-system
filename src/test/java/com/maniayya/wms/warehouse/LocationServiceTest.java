package com.maniayya.wms.warehouse;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.warehouse.dto.LocationRequest;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.LocationType;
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
class LocationServiceTest {

    @Mock LocationRepository locationRepository;
    @Mock WarehouseService warehouseService;
    @Mock InventoryRepository inventoryRepository;

    private LocationService service;
    private Warehouse warehouse;
    private Location bin;

    @BeforeEach
    void setUp() {
        service = new LocationService(locationRepository, new LocationMapper(), warehouseService, inventoryRepository);
        warehouse = new Warehouse();
        warehouse.setCode("CHN");
        ReflectionTestUtils.setField(warehouse, "id", 1L);
        bin = new Location();
        bin.setWarehouse(warehouse);
        bin.setCode("A-01");
        bin.setType(LocationType.STORAGE);
        ReflectionTestUtils.setField(bin, "id", 10L);
    }

    private LocationRequest request(String code, Boolean active) {
        return new LocationRequest(code, LocationType.STORAGE, 100, active);
    }

    @Test
    void createAddsABinToTheWarehouse() {
        when(warehouseService.find(1L)).thenReturn(warehouse);

        var response = service.create(1L, request("a-02", null));

        assertThat(response.code()).isEqualTo("A-02");
        assertThat(response.warehouseId()).isEqualTo(1L);
        verify(locationRepository).save(any());
    }

    @Test
    void cannotAddToAnInactiveWarehouse() {
        warehouse.setActive(false);
        when(warehouseService.find(1L)).thenReturn(warehouse);

        assertThatThrownBy(() -> service.create(1L, request("A-02", null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(locationRepository, never()).save(any());
    }

    @Test
    void duplicateCodeInTheSameWarehouseIsAConflict() {
        when(warehouseService.find(1L)).thenReturn(warehouse);
        when(locationRepository.existsByWarehouseIdAndCode(1L, "A-01")).thenReturn(true);

        assertThatThrownBy(() -> service.create(1L, request("A-01", null))).isInstanceOf(ConflictException.class);
    }

    @Test
    void updateChangesTheBinAndRefusesATakenCode() {
        when(locationRepository.findByIdAndWarehouseId(10L, 1L)).thenReturn(Optional.of(bin));

        assertThat(service.update(1L, 10L, request("A-09", true)).code()).isEqualTo("A-09");

        when(locationRepository.existsByWarehouseIdAndCodeAndIdNot(1L, "B-01", 10L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, 10L, request("B-01", true))).isInstanceOf(ConflictException.class);
    }

    @Test
    void cannotBeDeactivatedWhileItHoldsStock() {
        when(locationRepository.findByIdAndWarehouseId(10L, 1L)).thenReturn(Optional.of(bin));
        when(inventoryRepository.existsByLocationIdAndQuantityOnHandGreaterThan(10L, 0)).thenReturn(true);

        assertThatThrownBy(() -> service.deactivate(1L, 10L)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(1L, 10L, request("A-01", false)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(bin.isActive()).isTrue();
    }

    @Test
    void emptyBinCanBeDeactivated() {
        when(locationRepository.findByIdAndWarehouseId(10L, 1L)).thenReturn(Optional.of(bin));

        service.deactivate(1L, 10L);

        assertThat(bin.isActive()).isFalse();
    }

    @Test
    void binOfAnotherWarehouseIsNotFound() {
        when(locationRepository.findByIdAndWarehouseId(10L, 2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(2L, 10L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void searchChecksTheWarehouseExistsAndReturnsAPage() {
        when(locationRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(bin), PageRequest.of(0, 20), 1));

        var page = service.search(1L, null, LocationType.STORAGE, null, PageRequest.of(0, 20));

        assertThat(page.content()).hasSize(1);
        verify(warehouseService).find(1L);
    }
}
