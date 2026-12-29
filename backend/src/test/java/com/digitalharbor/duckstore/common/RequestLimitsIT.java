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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

    /** Another limit of the same parser: such a body is malformed, not too large. */
    @Test
    void aNumberWithTooManyDigitsIsMalformed() {
        Reply reply = send("POST", "/api/v1/ducks", duckJson("Red", "Large", "1".repeat(1_500), 1));

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("code").asText()).isEqualTo("MALFORMED_REQUEST");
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

    /**
     * Spring's form filter would read a form body in full, ahead of the size limit. The API takes
     * JSON only, so a form body must never be read: the version in it is not seen.
     */
    @Test
    void aFormBodyIsNeverReadSoItCannotBypassTheLimit() throws IOException, InterruptedException {
        long id = add("Red", "Large", "10", 1).body().get("id").asLong();
        byte[] form = ("version=0&padding=" + "a".repeat(20_000)).getBytes();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/ducks/" + id))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .method("DELETE", HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(form)))
                .build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM duck WHERE NOT deleted", Integer.class)).isEqualTo(1);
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

    /** A connection can die under a request before the pool notices; that is an outage, not a bug. */
    @Test
    void aConnectionKilledInMidRequestIsReportedAs503() throws Exception {
        add("Red", "Large", "10", 1);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try (Connection holder = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = holder.createStatement()) {
            holder.setAutoCommit(false);
            statement.execute("UPDATE duck SET quantity = quantity");
            Future<Reply> blocked = caller.submit(() -> add("Red", "Large", "10", 1));

            String killWaiter = "SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity "
                    + "WHERE wait_event_type = 'Lock'";
            long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
            while (jdbc.queryForObject(killWaiter, Integer.class) == 0) {
                assertThat(System.nanoTime()).isLessThan(deadline);
                Thread.sleep(20);
            }

            assertThat(blocked.get(10, TimeUnit.SECONDS).status()).isEqualTo(503);
            holder.rollback();
        } finally {
            caller.shutdownNow();
        }
    }
}
