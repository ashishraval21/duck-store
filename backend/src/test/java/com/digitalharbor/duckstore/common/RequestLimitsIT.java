package com.digitalharbor.duckstore.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Size and time limits: nothing may be arbitrarily large or wait for ever. */
class RequestLimitsIT extends IntegrationTest {

    private static final String PADDED = "{\"color\":\"Red\",\"size\":\"Large\",\"price\":1,"
            + " ".repeat(20_000) + "\"quantity\":1}";

    @Test
    void aBodyOverTheLimitIsRefused() {
        Reply reply = send("POST", "/api/v1/ducks", PADDED);

        assertThat(reply.status()).isEqualTo(413);
        assertThat(reply.body().get("code").asText()).isEqualTo("PAYLOAD_TOO_LARGE");
    }

    /** A chunked request declares no length, so the limit has to apply while reading. */
    @Test
    void aChunkedBodyOverTheLimitIsRefused() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/ducks"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(PADDED.getBytes())))
                .build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(413);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM duck", Integer.class)).isZero();
    }

    @Test
    void connectionsCarryDatabaseTimeouts() {
        assertThat(jdbc.queryForObject("SHOW statement_timeout", String.class)).isEqualTo("5s");
        assertThat(jdbc.queryForObject("SHOW lock_timeout", String.class)).isEqualTo("3s");
    }

    @Test
    void anAddStuckBehindALockFailsWith503InsteadOfWaiting() throws SQLException {
        add("Red", "Large", "10", 1);
        try (Connection holder = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = holder.createStatement()) {
            holder.setAutoCommit(false);
            statement.execute("UPDATE duck SET quantity = quantity");

            long start = System.nanoTime();
            Reply reply = add("Red", "Large", "10", 1);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
            assertThat(reply.status()).isEqualTo(503);
            assertThat(reply.body().get("code").asText()).isEqualTo("SERVICE_UNAVAILABLE");
            holder.rollback();
        }
        assertThat(jdbc.queryForObject("SELECT quantity FROM duck", Integer.class)).isEqualTo(1);
    }
}
