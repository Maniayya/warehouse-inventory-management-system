package com.maniayya.wms.integration;

import com.maniayya.wms.user.entity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UploadAndLoginIntegrationTest extends IntegrationTest {

    @Test
    void csvIsImportedInTheBackground() throws Exception {
        String csv = """
                sku,name,unitOfMeasure,reorderLevel,unitPrice
                CSV-1,First,EA,1,1.00
                CSV-2,"Second, with a comma",EA,1,2.00
                CSV-3,Broken,EA,x,3.00
                """;
        var accepted = mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/uploads/products")
                        .file(new MockMultipartFile("file", "products.csv", "text/csv", csv.getBytes()))
                        .header("Authorization", bearer(Role.ADMIN)))
                .andReturn().getResponse();
        assertThat(accepted.getStatus()).isEqualTo(202);
        long id = json.readTree(accepted.getContentAsString()).path("id").asLong();

        JsonNode job = waitUntilFinished(id);

        assertThat(job.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(job.path("successRows").asInt()).isEqualTo(2);
        assertThat(job.path("failedRows").asInt()).isEqualTo(1);
        assertThat(job.path("errors").path(0).asString()).startsWith("Row 4:");
        assertThat(get("/products?sku=CSV-").path("totalElements").asInt()).isEqualTo(2);
    }

    private JsonNode waitUntilFinished(long id) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(15));
        JsonNode job = get("/uploads/" + id);
        while (!job.path("status").asString().matches("COMPLETED|FAILED") && Instant.now().isBefore(deadline)) {
            Thread.sleep(100);
            job = get("/uploads/" + id);
        }
        return job;
    }

    /** Real login: bootstrap admin creates a user, who logs in and uses the token. */
    @Test
    void adminCreatesAUserWhoCanThenLogIn() throws Exception {
        String adminToken = login("admin", "Admin@12345");
        var created = mvc.perform(MockMvcRequestBuilders.post("/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"priya","email":"priya@example.com","password":"priya-pass-1","role":"MANAGER"}"""))
                .andReturn().getResponse();
        assertThat(created.getStatus()).isEqualTo(201);

        String token = login("priya", "priya-pass-1");
        var me = mvc.perform(MockMvcRequestBuilders.get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andReturn().getResponse();

        assertThat(json.readTree(me.getContentAsString()).path("role").asString()).isEqualTo("MANAGER");
        assertThat(call(HttpMethod.GET, "/users?username=priya", Role.ADMIN, null).body().path("totalElements").asInt())
                .isEqualTo(1);
    }

    private String login(String username, String password) throws Exception {
        var response = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return json.readTree(response.getContentAsString()).path("accessToken").asString();
    }
}
