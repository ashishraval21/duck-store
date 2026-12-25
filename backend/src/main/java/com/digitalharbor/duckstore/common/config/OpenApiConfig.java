package com.digitalharbor.duckstore.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Metadata shown in the generated OpenAPI document and Swagger UI. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Duck Store API", version = "v1",
                description = "Warehouse inventory and order pricing. Errors use RFC 7807 problem details."),
        servers = @Server(url = "/", description = "This server"))
public class OpenApiConfig {

    private static final String PROBLEM = "Problem";

    /**
     * Documents the errors every operation can return, and gives all error responses the problem
     * document body. Without this, springdoc shows the success type for annotated 404 and 409.
     */
    @Bean
    OpenApiCustomizer errorResponses() {
        return openApi -> {
            openApi.getComponents().addSchemas(PROBLEM, problemSchema());
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(OpenApiConfig::document));
        };
    }

    private static void document(Operation operation) {
        addIfAbsent(operation, "400", "VALIDATION_FAILED, MALFORMED_REQUEST or BAD_REQUEST");
        if (operation.getRequestBody() != null) {
            addIfAbsent(operation, "413", "PAYLOAD_TOO_LARGE");
            addIfAbsent(operation, "415", "UNSUPPORTED_MEDIA_TYPE");
        }
        addIfAbsent(operation, "500", "INTERNAL_ERROR");
        addIfAbsent(operation, "503", "SERVICE_UNAVAILABLE");
        operation.getResponses().forEach((status, response) -> {
            if (status.charAt(0) >= '4') {
                response.setContent(problemContent());
            }
        });
    }

    private static void addIfAbsent(Operation operation, String status, String codes) {
        operation.getResponses().computeIfAbsent(status, key -> new ApiResponse().description(codes));
    }

    private static Content problemContent() {
        return new Content().addMediaType("application/problem+json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM)));
    }

    private static Schema<?> problemSchema() {
        Schema<?> fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema())
                .addProperty("message", new StringSchema());
        return new ObjectSchema()
                .addProperty("type", new StringSchema())
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema())
                .addProperty("instance", new StringSchema())
                .addProperty("code", new StringSchema())
                .addProperty("errors", new ArraySchema().items(fieldError));
    }
}
