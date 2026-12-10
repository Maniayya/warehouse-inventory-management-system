package com.maniayya.wms.inventory;

import com.maniayya.wms.inventory.entity.Inventory;

/** "This much was reserved from this inventory row." */
public record Reservation(Inventory inventory, int quantity) {
}
