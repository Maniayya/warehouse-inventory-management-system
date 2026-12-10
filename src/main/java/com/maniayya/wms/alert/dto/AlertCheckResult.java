package com.maniayya.wms.alert.dto;

/** What one run of the check did. */
public record AlertCheckResult(int opened, int stillOpen, int resolved) {
}
