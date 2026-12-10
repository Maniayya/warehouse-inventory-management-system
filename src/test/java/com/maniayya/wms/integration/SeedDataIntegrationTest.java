package com.maniayya.wms.integration;

import com.maniayya.wms.seed.DemoDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Its own application and database (the extra property gives it a separate context). */
@TestPropertySource(properties = {"wms.seed.enabled=true", "wms.seed.user-password=Seed@12345"})
class SeedDataIntegrationTest extends IntegrationTest {

    @Autowired DemoDataSeeder seeder;

    @Test
    void loadsTheDemoDataOnceWithUsersForEveryRole() {
        assertDemoData();

        seeder.run(new DefaultApplicationArguments());   // a restart must not duplicate anything

        assertDemoData();
    }

    private void assertDemoData() {
        assertThat(total("/warehouses")).isEqualTo(2);
        long locations = 0;
        for (JsonNode warehouse : get("/warehouses").path("content")) {
            locations += total("/warehouses/" + warehouse.path("id").asLong() + "/locations");
        }
        assertThat(locations).isEqualTo(20);
        assertThat(total("/products")).isEqualTo(50);
        assertThat(total("/stock-movements?type=RECEIPT")).isEqualTo(50);
        assertThat(total("/users")).isEqualTo(3);
        assertThat(total("/users?role=ADMIN")).isEqualTo(1);
        assertThat(total("/users?role=MANAGER")).isEqualTo(1);
        assertThat(total("/users?role=OPERATOR")).isEqualTo(1);
        assertThat(total("/reports/low-stock")).isEqualTo(7);
    }

    private long total(String url) {
        return get(url).path("totalElements").asLong();
    }
}
