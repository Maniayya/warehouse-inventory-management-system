package com.maniayya.wms.adjustment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings from application.yml under "wms.adjustment".
 * An adjustment that moves MORE than this many units (up or down) waits for a manager.
 */
@ConfigurationProperties("wms.adjustment")
public record AdjustmentProperties(@DefaultValue("10") int approvalThreshold) {
}
