package com.maniayya.wms.report.dto;

import com.maniayya.wms.inventory.entity.MovementType;

public record MovementTotal(MovementType type, long movements, long units) {
}
