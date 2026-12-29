package com.digitalharbor.duckstore.common.config;

import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Caps the size of a request body, and refuses to guess between JSON types: {@code "2"} is not a
 * number and {@code 91} is not a country. The other strictness settings are in {@code application.yml}.
 */
@Configuration
public class JsonConfig {

    /** Valid requests are a few hundred bytes. */
    private static final int MAX_REQUEST_BYTES = 16_384;

    /**
     * The servlet container has no body limit for JSON. The parser counts while it reads, so chunked
     * requests, which declare no length, are covered too.
     */
    @Bean
    Jackson2ObjectMapperBuilderCustomizer limitedRequestSize() {
        return builder -> builder.postConfigurer(mapper -> mapper.getFactory().setStreamReadConstraints(
                StreamReadConstraints.builder().maxDocumentLength(MAX_REQUEST_BYTES).build()));
    }

    @Bean
    Jackson2ObjectMapperBuilderCustomizer strictScalarTypes() {
        return builder -> builder.postConfigurer(mapper -> {
            for (LogicalType number : new LogicalType[] {LogicalType.Integer, LogicalType.Float}) {
                mapper.coercionConfigFor(number).setCoercion(CoercionInputShape.String, CoercionAction.Fail);
            }
            mapper.coercionConfigFor(LogicalType.Textual)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
        });
    }
}
