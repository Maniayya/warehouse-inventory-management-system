package com.maniayya.wms.security;

import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole role table, through the real filter chain. Every call uses ids that do not exist,
 * so "allowed" shows up as 404 (or 400 for an empty body) and "not allowed" as 401 / 403.
 * Nothing is written. Needs the Docker database, like WmsApplicationTests.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;

    private String token(Role role) {
        User user = new User();
        user.setUsername("test-" + role.name().toLowerCase());
        user.setRole(role);
        return "Bearer " + jwtService.issue(user);
    }

    private int call(HttpMethod method, String url, Role role) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content("{}");
        if (role != null) {
            request.header("Authorization", token(role));
        }
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private void assertDenied(int status) {
        if (status != 401 && status != 403) {
            throw new AssertionError("expected 401/403 but got " + status);
        }
    }

    private void assertAllowed(int status) {
        if (status == 401 || status == 403) {
            throw new AssertionError("expected the call to pass security but got " + status);
        }
    }

    // ------------------------------------------------------------ public and anonymous

    @Test
    void loginSwaggerAndHealthAreOpen() throws Exception {
        assertAllowed(call(HttpMethod.POST, "/api/v1/auth/login", null));   // 400: empty body, but not 401
        assertAllowed(call(HttpMethod.GET, "/v3/api-docs", null));
        assertAllowed(call(HttpMethod.GET, "/actuator/health", null));
    }

    @Test
    void noTokenGetsJson401() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/v1/products"));
    }

    @Test
    void garbageTokenGets401() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/products").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongRoleGetsJson403() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/products").header("Authorization", token(Role.OPERATOR))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message", containsString("role")));
    }

    // ------------------------------------------------------------ reading

    @Test
    void everyRoleCanRead() throws Exception {
        for (Role role : Role.values()) {
            assertAllowed(call(HttpMethod.GET, "/api/v1/products", role));
            assertAllowed(call(HttpMethod.GET, "/api/v1/inventory", role));
            assertAllowed(call(HttpMethod.GET, "/api/v1/auth/me", role));
        }
    }

    // ------------------------------------------------------------ master data: ADMIN

    @Test
    void onlyAdminChangesMasterData() throws Exception {
        for (String url : new String[]{"/api/v1/products", "/api/v1/warehouses", "/api/v1/warehouses/1/locations"}) {
            assertDenied(call(HttpMethod.POST, url, Role.OPERATOR));
            assertDenied(call(HttpMethod.POST, url, Role.MANAGER));
            assertAllowed(call(HttpMethod.POST, url, Role.ADMIN));
        }
        assertDenied(call(HttpMethod.DELETE, "/api/v1/products/999999", Role.MANAGER));
        assertAllowed(call(HttpMethod.DELETE, "/api/v1/products/999999", Role.ADMIN));
    }

    @Test
    void onlyAdminManagesUsers() throws Exception {
        assertDenied(call(HttpMethod.GET, "/api/v1/users", Role.OPERATOR));
        assertDenied(call(HttpMethod.GET, "/api/v1/users", Role.MANAGER));
        assertAllowed(call(HttpMethod.GET, "/api/v1/users", Role.ADMIN));
        assertDenied(call(HttpMethod.POST, "/api/v1/users", Role.MANAGER));
    }

    // ------------------------------------------------------------ reports: MANAGER and above

    @Test
    void onlyManagersSeeReports() throws Exception {
        for (String url : new String[]{"low-stock", "stock-valuation", "top-moving", "daily-summary", "low-stock/alerts"}) {
            assertDenied(call(HttpMethod.GET, "/api/v1/reports/" + url, Role.OPERATOR));
            assertAllowed(call(HttpMethod.GET, "/api/v1/reports/" + url, Role.MANAGER));
            assertAllowed(call(HttpMethod.GET, "/api/v1/reports/" + url, Role.ADMIN));
        }
        // POST /check writes alerts, so here only the refusals are tried
        assertDenied(call(HttpMethod.POST, "/api/v1/reports/low-stock/check", null));
        assertDenied(call(HttpMethod.POST, "/api/v1/reports/low-stock/check", Role.OPERATOR));
    }

    // ------------------------------------------------------------ bulk upload: ADMIN

    @Test
    void onlyAdminUploadsFiles() throws Exception {
        assertDenied(call(HttpMethod.POST, "/api/v1/uploads/products", null));
        assertDenied(call(HttpMethod.POST, "/api/v1/uploads/products", Role.OPERATOR));
        assertDenied(call(HttpMethod.POST, "/api/v1/uploads/products", Role.MANAGER));
        assertAllowed(call(HttpMethod.POST, "/api/v1/uploads/products", Role.ADMIN));   // 415: not multipart
        assertAllowed(call(HttpMethod.GET, "/api/v1/uploads", Role.OPERATOR));
    }

    // ------------------------------------------------------------ operations: OPERATOR and above

    @Test
    void operatorsDoTheWarehouseWork() throws Exception {
        String[] urls = {"/api/v1/inbound-orders", "/api/v1/inbound-orders/999999/receive",
                "/api/v1/outbound-orders", "/api/v1/outbound-orders/999999/allocate",
                "/api/v1/outbound-orders/999999/pick", "/api/v1/outbound-orders/999999/ship",
                "/api/v1/adjustments", "/api/v1/inventory/transfer"};
        for (String url : urls) {
            assertDenied(call(HttpMethod.POST, url, null));
            for (Role role : Role.values()) {
                assertAllowed(call(HttpMethod.POST, url, role));
            }
        }
    }

    // ------------------------------------------------------------ approval: MANAGER and above

    @Test
    void onlyManagersDecideAdjustments() throws Exception {
        for (String action : new String[]{"approve", "reject"}) {
            String url = "/api/v1/adjustments/999999/" + action;
            assertDenied(call(HttpMethod.POST, url, Role.OPERATOR));
            assertAllowed(call(HttpMethod.POST, url, Role.MANAGER));
            assertAllowed(call(HttpMethod.POST, url, Role.ADMIN));
        }
    }
}
