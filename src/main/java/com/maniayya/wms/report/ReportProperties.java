package com.maniayya.wms.report;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.ZoneId;

/** Settings under "wms.reports". The time zone decides where a day begins. */
@ConfigurationProperties("wms.reports")
public record ReportProperties(@DefaultValue("UTC") ZoneId timeZone) {
}
