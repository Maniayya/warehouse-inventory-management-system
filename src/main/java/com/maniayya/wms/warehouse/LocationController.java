package com.maniayya.wms.warehouse;

import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.warehouse.dto.LocationRequest;
import com.maniayya.wms.warehouse.dto.LocationResponse;
import com.maniayya.wms.warehouse.entity.LocationType;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Locations")
@RestController
@RequestMapping("/api/v1/warehouses/{warehouseId}/locations")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping
    public PageResponse<LocationResponse> search(
            @PathVariable Long warehouseId,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) LocationType type,
            @RequestParam(required = false) Boolean active,
            @ParameterObject @PageableDefault(size = 20, sort = "code") Pageable pageable) {
        return locationService.search(warehouseId, code, type, active, pageable);
    }

    @GetMapping("/{locationId}")
    public LocationResponse get(@PathVariable Long warehouseId, @PathVariable Long locationId) {
        return locationService.get(warehouseId, locationId);
    }

    @PostMapping
    public ResponseEntity<LocationResponse> create(
            @PathVariable Long warehouseId, @Valid @RequestBody LocationRequest request) {
        LocationResponse created = locationService.create(warehouseId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{locationId}")
    public LocationResponse update(
            @PathVariable Long warehouseId,
            @PathVariable Long locationId,
            @Valid @RequestBody LocationRequest request) {
        return locationService.update(warehouseId, locationId, request);
    }

    @DeleteMapping("/{locationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long warehouseId, @PathVariable Long locationId) {
        locationService.deactivate(warehouseId, locationId);
    }
}
