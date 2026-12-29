package com.digitalharbor.duckstore.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.support.IntegrationTest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Only a listed origin may call the API from a browser on another host. */
@TestPropertySource(properties = "app.cors.allowed-origins=http://ui.test")
class CorsIT extends IntegrationTest {

    private HttpResponse<Void> preflightFrom(String origin) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/ducks"))
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,idempotency-key")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void aListedOriginIsAllowedAndOthersAreNot() throws IOException, InterruptedException {
        HttpResponse<Void> listed = preflightFrom("http://ui.test");
        HttpResponse<Void> other = preflightFrom("http://other.test");

        assertThat(listed.statusCode()).isEqualTo(200);
        assertThat(listed.headers().firstValue("Access-Control-Allow-Origin")).contains("http://ui.test");
        assertThat(other.statusCode()).isEqualTo(403);
        assertThat(other.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }
}
