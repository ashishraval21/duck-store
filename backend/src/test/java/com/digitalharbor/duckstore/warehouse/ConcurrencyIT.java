package com.digitalharbor.duckstore.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalharbor.duckstore.DuckStoreApplication;
import com.digitalharbor.duckstore.support.IntegrationTest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** The merge invariant and lost-update protection under simultaneous requests. */
class ConcurrencyIT extends IntegrationTest {

    private static final int REQUESTS = 50;

    /** Runs the calls on their own threads and releases them all at once. */
    private static <T> List<T> simultaneously(int count, IntFunction<T> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return call.apply(index);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @RepeatedTest(5)
    void identicalSimultaneousAddsProduceOneRecordWithEveryUnit() throws Exception {
        List<Reply> replies = simultaneously(REQUESTS, i -> add("Red", "XLarge", "200.00", i + 1));

        assertThat(replies).extracting(Reply::status).containsOnly(200, 201);
        assertThat(replies).filteredOn(r -> r.status() == 201).hasSize(1);
        assertThat(count("SELECT count(*) FROM duck")).isEqualTo(1);
        assertThat(count("SELECT quantity FROM duck")).isEqualTo(REQUESTS * (REQUESTS + 1) / 2);
    }

    @Test
    void simultaneousAddsOfDifferentPricesDoNotInterfere() throws Exception {
        simultaneously(REQUESTS, i -> add("Green", "Small", i % 5 + ".50", 2));

        assertThat(count("SELECT count(*) FROM duck")).isEqualTo(5);
        assertThat(count("SELECT min(quantity) FROM duck")).isEqualTo(20);
        assertThat(count("SELECT max(quantity) FROM duck")).isEqualTo(20);
    }

    /** Horizontal scaling: two application instances share nothing but the database. */
    @Test
    void theInvariantHoldsAcrossTwoApplicationInstances() throws Exception {
        try (ConfigurableApplicationContext second = new SpringApplicationBuilder(DuckStoreApplication.class)
                .run("--server.port=0", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username=" + POSTGRES.getUsername(),
                        "--spring.datasource.password=" + POSTGRES.getPassword(),
                        "--logging.level.root=WARN")) {
            int secondPort = Integer.parseInt(second.getEnvironment().getProperty("local.server.port"));

            simultaneously(REQUESTS, i -> send(i % 2 == 0 ? port : secondPort, "POST", "/api/v1/ducks",
                    duckJson("Black", "Medium", "5", 1)));

            assertThat(count("SELECT count(*) FROM duck")).isEqualTo(1);
            assertThat(count("SELECT quantity FROM duck")).isEqualTo(REQUESTS);
        }
    }

    /**
     * Deterministic version of the race: the second transaction starts while the first has inserted
     * but not committed, which is exactly the window a select-then-insert gets wrong.
     */
    @Test
    void aSecondTransactionWaitsForTheFirstAndThenMerges() throws Exception {
        ExecutorService other = Executors.newSingleThreadExecutor();
        try (Connection first = connect(); Connection second = connect()) {
            first.setAutoCommit(false);
            upsert(first);
            Future<?> blocked = other.submit(() -> {
                upsert(second);
                return null;
            });

            assertThatThrownBy(() -> blocked.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            first.commit();
            blocked.get(10, TimeUnit.SECONDS);
        } finally {
            other.shutdownNow();
        }
        assertThat(count("SELECT count(*) FROM duck")).isEqualTo(1);
        assertThat(count("SELECT quantity FROM duck")).isEqualTo(2);
    }

    @Test
    void ifTheFirstTransactionRollsBackTheSecondInserts() throws Exception {
        ExecutorService other = Executors.newSingleThreadExecutor();
        try (Connection first = connect(); Connection second = connect()) {
            first.setAutoCommit(false);
            upsert(first);
            Future<?> blocked = other.submit(() -> {
                upsert(second);
                return null;
            });
            first.rollback();
            blocked.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw new AssertionError(e.getCause());
        } finally {
            other.shutdownNow();
        }
        assertThat(count("SELECT quantity FROM duck")).isEqualTo(1);
    }

    @Test
    void simultaneousEditsOfOneVersionLetExactlyOneWin() throws Exception {
        long id = add("Red", "Large", "10", 5).body().get("id").asLong();

        List<Reply> replies = simultaneously(20,
                i -> send("PUT", "/api/v1/ducks/" + id, updateJson("10", 100 + i, 0)));

        assertThat(replies).filteredOn(r -> r.status() == 200).hasSize(1);
        assertThat(replies).filteredOn(r -> r.status() == 409).hasSize(19);
    }

    /** An edit may win or lose against the adds, but it must never erase units it did not see. */
    @RepeatedTest(5)
    void anEditRacingWithAddsNeverLosesStock() throws Exception {
        long id = add("Red", "Large", "10", 1000).body().get("id").asLong();

        List<Reply> replies = simultaneously(21, i -> i == 10
                ? send("PUT", "/api/v1/ducks/" + id, updateJson("10", 0, 0))
                : add("Red", "Large", "10", 1));

        boolean editWon = replies.get(10).status() == 200;
        if (editWon) {
            // the edit saw version 0, so no add had committed; all 20 adds came after it
            assertThat(count("SELECT quantity FROM duck")).isEqualTo(20);
        } else {
            assertThat(replies.get(10).status()).isEqualTo(409);
            assertThat(count("SELECT quantity FROM duck")).isEqualTo(1020);
        }
    }

    /** The delete wins only if no add committed first; either way every accepted unit survives. */
    @RepeatedTest(5)
    void addsRacingWithADeleteNeverDeleteUnseenStock() throws Exception {
        long id = add("Yellow", "XSmall", "1", 1).body().get("id").asLong();

        List<Reply> replies = simultaneously(21, i -> i == 10
                ? send("DELETE", "/api/v1/ducks/" + id + "?version=0", null)
                : add("Yellow", "XSmall", "1", 1));

        boolean deleteWon = replies.get(10).status() == 204;
        assertThat(replies.get(10).status()).isIn(204, 409);
        assertThat(count("SELECT count(*) FROM duck WHERE NOT deleted")).isEqualTo(1);
        assertThat(count("SELECT sum(quantity) FROM duck")).isEqualTo(21);
        // a delete that won removed only the single unit it had seen
        assertThat(count("SELECT coalesce(sum(quantity), 0) FROM duck WHERE deleted")).isEqualTo(deleteWon ? 1 : 0);
    }

    @RepeatedTest(10)
    void aDeleteRacingAnEditOfTheSameVersionLetsExactlyOneWin() throws Exception {
        long id = add("Red", "Large", "10", 5).body().get("id").asLong();

        List<Reply> replies = simultaneously(2, i -> i == 0
                ? send("DELETE", "/api/v1/ducks/" + id + "?version=0", null)
                : send("PUT", "/api/v1/ducks/" + id, updateJson("10", 50, 0)));

        int delete = replies.get(0).status();
        int edit = replies.get(1).status();
        if (delete == 204) {
            assertThat(edit).isIn(404, 409);
            assertThat(count("SELECT quantity FROM duck WHERE deleted")).isEqualTo(5);
        } else {
            assertThat(delete).isEqualTo(409);
            assertThat(edit).isEqualTo(200);
            assertThat(count("SELECT quantity FROM duck WHERE NOT deleted")).isEqualTo(50);
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    /** The repository's statement, run on a hand-managed connection. */
    private static void upsert(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO duck (color, size, price, quantity) VALUES ('RED', 'LARGE', 10, 1)
                    ON CONFLICT (color, size, price) WHERE deleted = FALSE
                    DO UPDATE SET quantity = duck.quantity + EXCLUDED.quantity, version = duck.version + 1
                    """);
        }
    }
}
