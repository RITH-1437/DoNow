package com.donow.gateway.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI donowGatewayOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("DoNow API Gateway")
                        .version("1.0.0")
                        .description("Entry point for the DoNow platform. Aggregated service specs are available "
                                + "from the Swagger UI service dropdown."))
                .addServersItem(new Server()
                        .url("http://localhost:1437")
                        .description("DoNow API Gateway"))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .name("bearerAuth")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token returned by POST /api/auth/login")));
    }
}
