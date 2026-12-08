package com.maniayya.wms.warehouse;

import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.warehouse.dto.LocationRequest;
import com.maniayya.wms.warehouse.dto.LocationResponse;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.LocationType;
import com.maniayya.wms.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocationService {

    private final LocationRepository locationRepository;
    private final LocationMapper locationMapper;
    private final WarehouseService warehouseService;
    private final InventoryRepository inventoryRepository;

    public PageResponse<LocationResponse> search(
            Long warehouseId, String code, LocationType type, Boolean active, Pageable pageable) {
        warehouseService.find(warehouseId);   // 404 for an unknown warehouse, not an empty list
        Specification<Location> inWarehouse =
                (root, query, builder) -> builder.equal(root.get("warehouse").get("id"), warehouseId);
        Specification<Location> filter = Specification.allOf(List.of(
                inWarehouse,
                Filters.contains("code", code),
                Filters.equalTo("type", type),
                Filters.equalTo("active", active)));
        return PageResponse.from(locationRepository.findAll(filter, pageable).map(locationMapper::toResponse));
    }

    public LocationResponse get(Long warehouseId, Long locationId) {
        return locationMapper.toResponse(find(warehouseId, locationId));
    }

    @Transactional
    public LocationResponse create(Long warehouseId, LocationRequest request) {
        Warehouse warehouse = warehouseService.find(warehouseId);
        if (!warehouse.isActive()) {
            throw new BusinessRuleException(
                    "Cannot add locations to inactive warehouse " + warehouse.getCode());
        }
        if (locationRepository.existsByWarehouseIdAndCode(warehouseId, request.code())) {
            throw duplicateCode(request.code());
        }
        Location location = new Location();
        location.setWarehouse(warehouse);
        locationMapper.apply(request, location);
        locationRepository.save(location);
        log.info("Created location {} in warehouse {}", location.getCode(), warehouse.getCode());
        return locationMapper.toResponse(location);
    }

    @Transactional
    public LocationResponse update(Long warehouseId, Long locationId, LocationRequest request) {
        Location location = find(warehouseId, locationId);
        if (locationRepository.existsByWarehouseIdAndCodeAndIdNot(warehouseId, request.code(), locationId)) {
            throw duplicateCode(request.code());
        }
        if (Boolean.FALSE.equals(request.active())) {
            requireNoStock(location);
        }
        locationMapper.apply(request, location);
        locationRepository.flush();
        log.info("Updated location {} (id={})", location.getCode(), locationId);
        return locationMapper.toResponse(location);
    }

    @Transactional
    public void deactivate(Long warehouseId, Long locationId) {
        Location location = find(warehouseId, locationId);
        requireNoStock(location);
        location.setActive(false);
        log.info("Deactivated location {} (id={})", location.getCode(), locationId);
    }

    private void requireNoStock(Location location) {
        if (inventoryRepository.existsByLocationIdAndQuantityOnHandGreaterThan(location.getId(), 0)) {
            throw new BusinessRuleException(
                    "Cannot deactivate location " + location.getCode() + " while it still holds stock");
        }
    }

    private Location find(Long warehouseId, Long locationId) {
        return locationRepository.findByIdAndWarehouseId(locationId, warehouseId)
                .orElseThrow(() -> new NotFoundException(
                        "Location " + locationId + " not found in warehouse " + warehouseId));
    }

    private ConflictException duplicateCode(String code) {
        return new ConflictException("This warehouse already has a location with code " + code);
    }
}
