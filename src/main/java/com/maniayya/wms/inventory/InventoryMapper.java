package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.dto.InventoryResponse;
import com.maniayya.wms.inventory.dto.StockMovementResponse;
import com.maniayya.wms.inventory.entity.Inventory;
import com.maniayya.wms.inventory.entity.StockMovement;
import com.maniayya.wms.product.entity.Product;
import com.maniayya.wms.warehouse.entity.Location;
import com.maniayya.wms.warehouse.entity.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class InventoryMapper {

    public InventoryResponse toResponse(Inventory inventory) {
        Product product = inventory.getProduct();
        Location location = inventory.getLocation();
        Warehouse warehouse = location.getWarehouse();
        return new InventoryResponse(
                inventory.getId(),
                product.getId(),
                product.getSku(),
                product.getName(),
                warehouse.getId(),
                warehouse.getCode(),
                location.getId(),
                location.getCode(),
                inventory.getQuantityOnHand(),
                inventory.getQuantityReserved(),
                inventory.getQuantityAvailable(),
                inventory.getCreatedAt(),
                inventory.getUpdatedAt());
    }

    public StockMovementResponse toResponse(StockMovement movement) {
        Location from = movement.getFromLocation();
        Location to = movement.getToLocation();
        return new StockMovementResponse(
                movement.getId(),
                movement.getProduct().getId(),
                movement.getProduct().getSku(),
                from == null ? null : from.getId(),
                from == null ? null : from.getCode(),
                to == null ? null : to.getId(),
                to == null ? null : to.getCode(),
                movement.getQuantity(),
                movement.getType(),
                movement.getReferenceNo(),
                movement.getPerformedBy(),
                movement.getCreatedAt());
    }
}
