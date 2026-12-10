package com.maniayya.wms.outbound.entity;

public enum OutboundStatus {
    CREATED,     // order registered, nothing reserved
    ALLOCATED,   // stock reserved for every line
    PICKED,      // stock taken out of its locations
    SHIPPED,     // order closed
    CANCELLED
}
