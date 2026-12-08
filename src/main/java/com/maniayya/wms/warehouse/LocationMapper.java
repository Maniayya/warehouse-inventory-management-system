package com.maniayya.wms.warehouse;

import com.maniayya.wms.warehouse.dto.LocationRequest;
import com.maniayya.wms.warehouse.dto.LocationResponse;
import com.maniayya.wms.warehouse.entity.Location;
import org.springframework.stereotype.Component;

@Component
public class LocationMapper {

    public void apply(LocationRequest request, Location location) {
        location.setCode(request.code());
        location.setType(request.type());
        location.setCapacity(request.capacity());
        if (request.active() != null) {
            location.setActive(request.active());
        }
    }

    public LocationResponse toResponse(Location location) {
        return new LocationResponse(
                location.getId(),
                location.getWarehouse().getId(),
                location.getCode(),
                location.getType(),
                location.getCapacity(),
                location.isActive(),
                location.getCreatedAt(),
                location.getUpdatedAt());
    }
}
