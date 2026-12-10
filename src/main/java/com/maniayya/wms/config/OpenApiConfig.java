package com.maniayya.wms.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI settings.
 * Swagger UI: http://localhost:8080/swagger-ui.html
 * Raw spec:   http://localhost:8080/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI wmsOpenApi() {
        return new OpenAPI()
                // the "Authorize" button in Swagger UI: paste the token from POST /auth/login
                .components(new Components().addSecuritySchemes("bearer-jwt", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"))
                .info(new Info()
                        .title("Warehouse & Inventory Management System API")
                        .version("v1")
                        .description("Warehouses, bin locations, products and inventory; inbound receiving, "
                                + "outbound orders, adjustments with approval, CSV uploads and reports. "
                                + "Log in with POST /api/v1/auth/login, then use the Authorize button.")
                        .contact(new Contact().name("Maniayya E")));
    }
}
