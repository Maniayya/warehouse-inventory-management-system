package com.maniayya.wms.inbound.entity;

public enum InboundStatus {
    CREATED,        // order registered, goods not here yet
    RECEIVED,       // goods are in a RECEIVING location
    PUTAWAY_DONE,   // goods have been moved to STORAGE locations
    CANCELLED       // exists in the database; no cancel API in this project
}
