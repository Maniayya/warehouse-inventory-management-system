package com.maniayya.wms.warehouse;

import com.maniayya.wms.warehouse.dto.WarehouseRequest;
import com.maniayya.wms.warehouse.dto.WarehouseResponse;
import com.maniayya.wms.warehouse.entity.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class WarehouseMapper {

    public void apply(WarehouseRequest request, Warehouse warehouse) {
        warehouse.setCode(request.code());
        warehouse.setName(request.name());
        warehouse.setAddress(request.address());
        if (request.active() != null) {
            warehouse.setActive(request.active());
        }
    }

    public WarehouseResponse toResponse(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getAddress(),
                warehouse.isActive(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt());
    }
}
