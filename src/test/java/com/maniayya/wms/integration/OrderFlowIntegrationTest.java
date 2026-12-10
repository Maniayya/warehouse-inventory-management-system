package com.maniayya.wms.integration;

import com.maniayya.wms.user.entity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Goods in, goods out: rules 1 to 5 and 8 against the real database. */
class OrderFlowIntegrationTest extends IntegrationTest {

    @Test
    void receivePutAwayAllocatePickAndShip() {
        Site site = newSite();

        // receive 15 into the dock
        JsonNode inbound = post("/inbound-orders", Role.OPERATOR, """
                {"warehouseId":%d,"supplierName":"Supplier","lines":[{"productId":%d,"expectedQty":15}]}"""
                .formatted(site.warehouseId(), site.productId()));
        long inboundId = inbound.path("id").asLong();
        long lineId = inbound.path("lines").path(0).path("id").asLong();
        post("/inbound-orders/" + inboundId + "/receive", Role.OPERATOR,
                "{\"locationId\":%d}".formatted(site.receivingId()));

        // stock still in RECEIVING cannot be sold (rule 3)
        long early = newOutboundOrder(site, 1);
        assertThat(call(HttpMethod.POST, "/outbound-orders/" + early + "/allocate", Role.OPERATOR, null).status())
                .isEqualTo(422);

        // 5 go to bin A first, then 10 to bin B
        post("/inbound-orders/" + inboundId + "/putaway", Role.OPERATOR, """
                {"entries":[{"lineId":%d,"locationId":%d,"quantity":5}]}""".formatted(lineId, site.binA()));
        post("/inbound-orders/" + inboundId + "/putaway", Role.OPERATOR, """
                {"entries":[{"lineId":%d,"locationId":%d,"quantity":10}]}""".formatted(lineId, site.binB()));

        // FIFO: all of bin A, the rest from bin B (rule 4)
        long order = newOutboundOrder(site, 8);
        JsonNode allocations = post("/outbound-orders/" + order + "/allocate", Role.OPERATOR, null)
                .path("lines").path(0).path("allocations");
        assertThat(allocations).hasSize(2);
        assertThat(allocations.path(0).path("locationCode").asString()).isEqualTo("A-01");
        assertThat(allocations.path(0).path("quantity").asInt()).isEqualTo(5);
        assertThat(allocations.path(1).path("quantity").asInt()).isEqualTo(3);
        assertThat(reserved(site.productId())).isEqualTo(8);

        // shipping before picking is refused (rule 8)
        assertThat(call(HttpMethod.POST, "/outbound-orders/" + order + "/ship", Role.OPERATOR, null).status())
                .isEqualTo(422);

        post("/outbound-orders/" + order + "/pick", Role.OPERATOR, null);   // rule 5
        assertThat(onHand(site.productId())).isEqualTo(7);
        assertThat(reserved(site.productId())).isZero();
        assertThat(post("/outbound-orders/" + order + "/ship", Role.OPERATOR, null).path("status").asString())
                .isEqualTo("SHIPPED");

        // every change left a movement (rule 2): 1 receipt, 2 putaways, 2 picks
        JsonNode movements = get("/stock-movements?size=50&productId=" + site.productId());
        assertThat(movements.path("totalElements").asInt()).isEqualTo(5);
        assertThat(get("/stock-movements?type=PICK&productId=" + site.productId()).path("totalElements").asInt())
                .isEqualTo(2);
    }

    @Test
    void shortOrderReservesNothingAndCancelReleases() {
        Site site = newSite();
        addStock(site.productId(), site.binA(), 6);

        long tooBig = newOutboundOrder(site, 7);
        assertThat(call(HttpMethod.POST, "/outbound-orders/" + tooBig + "/allocate", Role.OPERATOR, null).status())
                .isEqualTo(422);
        assertThat(reserved(site.productId())).isZero();

        long order = newOutboundOrder(site, 4);
        post("/outbound-orders/" + order + "/allocate", Role.OPERATOR, null);
        assertThat(reserved(site.productId())).isEqualTo(4);
        post("/outbound-orders/" + order + "/cancel", Role.OPERATOR, null);
        assertThat(reserved(site.productId())).isZero();
        assertThat(onHand(site.productId())).isEqualTo(6);
    }

    @Test
    void transferMovesStockButNeverMoreThanExists() {
        Site site = newSite();
        addStock(site.productId(), site.binA(), 6);
        String transfer = "{\"productId\":%d,\"fromLocationId\":%d,\"toLocationId\":%d,\"quantity\":%d}";

        post("/inventory/transfer", Role.OPERATOR,
                transfer.formatted(site.productId(), site.binA(), site.binB(), 4));
        Response tooMuch = call(HttpMethod.POST, "/inventory/transfer", Role.OPERATOR,
                transfer.formatted(site.productId(), site.binA(), site.binB(), 3));

        assertThat(tooMuch.status()).isEqualTo(422);
        assertThat(onHand(site.productId())).isEqualTo(6);
    }

    @Test
    void searchFiltersRunInTheDatabase() {
        Site site = newSite();
        addStock(site.productId(), site.binA(), 2);

        assertThat(get("/inventory?warehouseId=" + site.warehouseId()).path("totalElements").asInt()).isEqualTo(1);
        assertThat(get("/warehouses/" + site.warehouseId() + "/locations?type=STORAGE").path("totalElements").asInt())
                .isEqualTo(2);
        assertThat(call(HttpMethod.GET, "/products?sort=nonsense", Role.OPERATOR, null).status()).isEqualTo(400);
        // % typed by a user is plain text, not a wildcard
        assertThat(get("/products?sku=%25").path("totalElements").asInt()).isZero();
    }
}
