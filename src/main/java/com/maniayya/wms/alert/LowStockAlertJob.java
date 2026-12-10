package com.maniayya.wms.alert;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs the low-stock check on a timer. The schedule is in application.yml (wms.alerts.low-stock-cron:
 * second minute hour day month weekday). It runs in every instance of the app, so with more than
 * one instance a shared lock (for example ShedLock) would be needed.
 */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class LowStockAlertJob {

    private final LowStockAlertService alertService;

    @Scheduled(cron = "${wms.alerts.low-stock-cron}", zone = "${wms.reports.time-zone}")
    void run() {
        alertService.check();
    }
}
