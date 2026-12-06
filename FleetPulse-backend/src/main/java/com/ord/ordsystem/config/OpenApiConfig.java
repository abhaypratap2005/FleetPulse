package com.ord.ordsystem.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger UI configuration.
 * Accessible at: /swagger-ui/index.html
 * API docs:      /v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI fleetPulseOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FleetPulse API")
                        .description("Real-Time Fleet Dispatch & Telemetry Platform — Phase 2")
                        .version("2.0.0")
                        .contact(new Contact().name("FleetPulse Team").email("fleetpulse@example.com"))
                        .license(new License().name("MIT")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Enter the JWT access token from POST /auth/login")
                        )
                );
    }
}
