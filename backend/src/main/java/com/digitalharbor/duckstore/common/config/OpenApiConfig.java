package com.digitalharbor.duckstore.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/** Metadata shown in the generated OpenAPI document and Swagger UI. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Duck Store API", version = "v1",
                description = "Warehouse inventory and order pricing. Errors use RFC 7807 problem details."),
        servers = @Server(url = "/", description = "This server"))
public class OpenApiConfig {
}
