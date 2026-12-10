package com.maniayya.wms.integration;

import com.maniayya.wms.security.JwtService;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base class: the whole application, a real database, and requests that pass through security.
 * All subclasses share one application and one database, so every test creates its own
 * warehouse and products and never assumes the tables are empty.
 */
@SpringBootTest(properties = {"spring.jpa.show-sql=false", "logging.level.com.maniayya.wms=INFO"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired protected MockMvc mvc;
    @Autowired protected JwtService jwtService;
    @Autowired protected ObjectMapper json;

    protected record Response(int status, JsonNode body) {
    }

    /** One warehouse with a receiving dock, two storage bins and one product. */
    protected record Site(long warehouseId, long receivingId, long binA, long binB, long productId) {
    }

    protected String bearer(Role role) {
        User user = new User();
        user.setUsername("it-" + role.name().toLowerCase());
        user.setRole(role);
        return "Bearer " + jwtService.issue(user);
    }

    protected Response call(HttpMethod method, String url, Role role, String body) {
        try {
            var request = MockMvcRequestBuilders.request(method, "/api/v1" + url)
                    .header("Authorization", bearer(role));
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).content(body);
            }
            var response = mvc.perform(request).andReturn().getResponse();
            String text = response.getContentAsString();
            return new Response(response.getStatus(), text.isBlank() ? json.createObjectNode() : json.readTree(text));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected JsonNode get(String url) {
        Response response = call(HttpMethod.GET, url, Role.ADMIN, null);
        assertThat(response.status()).as("GET %s: %s", url, response.body()).isEqualTo(200);
        return response.body();
    }

    /** POST that must succeed. */
    protected JsonNode post(String url, Role role, String body) {
        Response response = call(HttpMethod.POST, url, role, body);
        assertThat(response.status()).as("POST %s: %s", url, response.body()).isBetween(200, 202);
        return response.body();
    }

    protected Site newSite() {
        String n = "IT" + SEQUENCE.incrementAndGet();
        long warehouse = post("/warehouses", Role.ADMIN, """
                {"code":"%s","name":"Test %s"}""".formatted(n, n)).path("id").asLong();
        long receiving = newLocation(warehouse, "RCV", "RECEIVING");
        long binA = newLocation(warehouse, "A-01", "STORAGE");
        long binB = newLocation(warehouse, "B-01", "STORAGE");
        return new Site(warehouse, receiving, binA, binB, newProduct("SKU-" + n, 0));
    }

    protected long newLocation(long warehouseId, String code, String type) {
        return post("/warehouses/" + warehouseId + "/locations", Role.ADMIN, """
                {"code":"%s","type":"%s"}""".formatted(code, type)).path("id").asLong();
    }

    protected long newProduct(String sku, int reorderLevel) {
        return post("/products", Role.ADMIN, """
                {"sku":"%s","name":"%s","unitOfMeasure":"EA","reorderLevel":%d,"unitPrice":2.50}"""
                .formatted(sku, sku, reorderLevel)).path("id").asLong();
    }

    /** Adds stock with a small, automatically approved adjustment (10 units at most). */
    protected void addStock(long productId, long locationId, int quantity) {
        post("/adjustments", Role.OPERATOR, """
                {"productId":%d,"locationId":%d,"quantityChange":%d,"reason":"test setup"}"""
                .formatted(productId, locationId, quantity));
    }

    protected int onHand(long productId) {
        return sum(productId, "quantityOnHand");
    }

    protected int reserved(long productId) {
        return sum(productId, "quantityReserved");
    }

    private int sum(long productId, String field) {
        int total = 0;
        for (JsonNode row : get("/inventory?size=100&productId=" + productId).path("content")) {
            total += row.path(field).asInt();
        }
        return total;
    }

    protected long newOutboundOrder(Site site, int quantity) {
        return post("/outbound-orders", Role.OPERATOR, """
                {"warehouseId":%d,"customerName":"Customer","lines":[{"productId":%d,"orderedQty":%d}]}"""
                .formatted(site.warehouseId(), site.productId(), quantity)).path("id").asLong();
    }

    /** Runs the same kind of request from several threads that all start at the same moment. */
    protected List<Integer> inParallel(int threads, IntFunction<Response> request) {
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    go.await();
                    return request.apply(index).status();
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
            return statuses;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
