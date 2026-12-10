package com.maniayya.wms.integration;

import com.maniayya.wms.user.entity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApprovalAndReportIntegrationTest extends IntegrationTest {

    /** Rule 6, including who is recorded. */
    @Test
    void bigAdjustmentWaitsForAManager() {
        Site site = newSite();

        JsonNode pending = post("/adjustments", Role.OPERATOR, """
                {"productId":%d,"locationId":%d,"quantityChange":40,"reason":"recount"}"""
                .formatted(site.productId(), site.binA()));
        long id = pending.path("id").asLong();
        assertThat(pending.path("status").asString()).isEqualTo("PENDING");
        assertThat(pending.path("requestedBy").asString()).isEqualTo("it-operator");
        assertThat(onHand(site.productId())).isZero();
        assertThat(call(HttpMethod.POST, "/adjustments/" + id + "/approve", Role.OPERATOR, null).status())
                .isEqualTo(403);

        JsonNode approved = post("/adjustments/" + id + "/approve", Role.MANAGER, null);

        assertThat(approved.path("reviewedBy").asString()).isEqualTo("it-manager");
        assertThat(onHand(site.productId())).isEqualTo(40);
    }

    @Test
    void reportsAndAlertsReadRealData() {
        Site site = newSite();
        long scarce = newProduct("SCARCE-" + site.warehouseId(), 8);
        addStock(scarce, site.binA(), 3);

        JsonNode valuation = get("/reports/stock-valuation?warehouseId=" + site.warehouseId());
        assertThat(valuation.path("totalValue").asDouble()).isEqualTo(7.50);

        JsonNode today = get("/reports/daily-summary?warehouseId=" + site.warehouseId());
        assertThat(today.path("netAdjustment").asInt()).isEqualTo(3);

        post("/reports/low-stock/check", Role.MANAGER, null);
        assertThat(openAlertProducts()).contains(scarce);

        addStock(scarce, site.binA(), 10);
        post("/reports/low-stock/check", Role.MANAGER, null);
        assertThat(openAlertProducts()).doesNotContain(scarce);

        JsonNode top = get("/reports/top-moving?warehouseId=" + site.warehouseId());
        assertThat(top).isEmpty();   // nothing was picked here
    }

    private List<Long> openAlertProducts() {
        List<Long> ids = new ArrayList<>();
        for (JsonNode alert : get("/reports/low-stock/alerts?status=OPEN&size=100").path("content")) {
            ids.add(alert.path("productId").asLong());
        }
        return ids;
    }
}
