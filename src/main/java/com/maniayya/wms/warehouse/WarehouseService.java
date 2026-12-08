package com.maniayya.wms.warehouse;

import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.inventory.InventoryRepository;
import com.maniayya.wms.warehouse.dto.WarehouseRequest;
import com.maniayya.wms.warehouse.dto.WarehouseResponse;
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
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final WarehouseMapper warehouseMapper;
    private final InventoryRepository inventoryRepository;

    public PageResponse<WarehouseResponse> search(String code, String name, Boolean active, Pageable pageable) {
        Specification<Warehouse> filter = Specification.allOf(List.of(
                Filters.contains("code", code),
                Filters.contains("name", name),
                Filters.equalTo("active", active)));
        return PageResponse.from(warehouseRepository.findAll(filter, pageable).map(warehouseMapper::toResponse));
    }

    public WarehouseResponse get(Long id) {
        return warehouseMapper.toResponse(find(id));
    }

    @Transactional
    public WarehouseResponse create(WarehouseRequest request) {
        if (warehouseRepository.existsByCode(request.code())) {
            throw duplicateCode(request.code());
        }
        Warehouse warehouse = new Warehouse();
        warehouseMapper.apply(request, warehouse);
        warehouseRepository.save(warehouse);
        log.info("Created warehouse {} (id={})", warehouse.getCode(), warehouse.getId());
        return warehouseMapper.toResponse(warehouse);
    }

    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest request) {
        Warehouse warehouse = find(id);
        if (warehouseRepository.existsByCodeAndIdNot(request.code(), id)) {
            throw duplicateCode(request.code());
        }
        if (Boolean.FALSE.equals(request.active())) {
            requireNoStock(warehouse);
        }
        warehouseMapper.apply(request, warehouse);
        warehouseRepository.flush();
        log.info("Updated warehouse {} (id={})", warehouse.getCode(), id);
        return warehouseMapper.toResponse(warehouse);
    }

    @Transactional
    public void deactivate(Long id) {
        Warehouse warehouse = find(id);
        requireNoStock(warehouse);
        warehouse.setActive(false);
        log.info("Deactivated warehouse {} (id={})", warehouse.getCode(), id);
    }

    private void requireNoStock(Warehouse warehouse) {
        if (inventoryRepository.existsByLocationWarehouseIdAndQuantityOnHandGreaterThan(warehouse.getId(), 0)) {
            throw new BusinessRuleException(
                    "Cannot deactivate warehouse " + warehouse.getCode() + " while it still holds stock");
        }
    }

    /** Also used by LocationService. */
    Warehouse find(Long id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Warehouse not found: " + id));
    }

    private ConflictException duplicateCode(String code) {
        return new ConflictException("A warehouse with code " + code + " already exists");
    }
}
