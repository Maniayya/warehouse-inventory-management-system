package com.maniayya.wms.integration;

import com.maniayya.wms.user.entity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rule 7 with real threads and a real database: optimistic locking, one retry, then 409.
 * Which request wins is random, so the tests check what must ALWAYS be true.
 */
class ConcurrencyIntegrationTest extends IntegrationTest {

    @Test
    void ordersCompetingForTheSameStockNeverOversell() {
        Site site = newSite();
        addStock(site.productId(), site.binA(), 10);
        List<Long> orders = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            orders.add(newOutboundOrder(site, 3));
        }

        List<Integer> statuses = inParallel(8, i ->
                call(HttpMethod.POST, "/outbound-orders/" + orders.get(i) + "/allocate", Role.OPERATOR, null));

        long winners = statuses.stream().filter(status -> status == 200).count();
        assertThat(statuses).isSubsetOf(200, 409, 422);
        assertThat(winners).isBetween(1L, 3L);
        assertThat(reserved(site.productId())).isEqualTo((int) winners * 3);
        assertThat(onHand(site.productId())).isEqualTo(10);
    }

    @Test
    void oneOrderCanOnlyBeAllocatedOnce() {
        Site site = newSite();
        addStock(site.productId(), site.binA(), 10);
        long order = newOutboundOrder(site, 3);

        List<Integer> statuses = inParallel(6, i ->
                call(HttpMethod.POST, "/outbound-orders/" + order + "/allocate", Role.OPERATOR, null));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(reserved(site.productId())).isEqualTo(3);
    }

    @Test
    void simultaneousApprovalsChangeStockOnce() {
        Site site = newSite();
        long adjustment = post("/adjustments", Role.OPERATOR, """
                {"productId":%d,"locationId":%d,"quantityChange":20,"reason":"pallet"}"""
                .formatted(site.productId(), site.binA())).path("id").asLong();

        List<Integer> statuses = inParallel(6, i ->
                call(HttpMethod.POST, "/adjustments/" + adjustment + "/approve", Role.MANAGER, null));

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(onHand(site.productId())).isEqualTo(20);
    }
}
