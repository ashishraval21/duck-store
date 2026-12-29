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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** The merge invariant and lost-update protection under simultaneous requests. */
class ConcurrencyIT extends IntegrationTest {

    private static final int REQUESTS = 50;

    /** The head start in milliseconds runs from -20 to 19, so that each side wins some rounds. */
    private static final int RACE_ROUNDS = 40;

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

    /** Makes the call after a delay; a negative delay is none. */
    private static <T> T after(int millis, Supplier<T> call) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return call.get();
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

    /**
     * An edit may win or lose against the adds, but it must never erase units it did not see. Both
     * outcomes have to occur, otherwise the test would prove only one of them.
     */
    @Test
    void anEditRacingWithAddsNeverLosesStock() throws Exception {
        Set<Boolean> outcomes = new HashSet<>();
        for (int round = 0; round < RACE_ROUNDS; round++) {
            jdbc.execute("TRUNCATE TABLE duck");
            long id = add("Red", "Large", "10", 1000).body().get("id").asLong();
            int headStart = round - RACE_ROUNDS / 2;

            List<Reply> replies = simultaneously(21, i -> i == 10
                    ? after(-headStart, () -> send("PUT", "/api/v1/ducks/" + id, updateJson("10", 0, 0)))
                    : after(headStart, () -> add("Red", "Large", "10", 1)));

            boolean editWon = replies.get(10).status() == 200;
            outcomes.add(editWon);
            assertThat(replies.get(10).status()).isIn(200, 409);
            // an edit that won saw version 0, so no add had committed; all 20 adds came after it
            assertThat(count("SELECT quantity FROM duck")).isEqualTo(editWon ? 20 : 1020);
        }
        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
    }

    /** The delete wins only if no add committed first; either way every accepted unit survives. */
    @Test
    void addsRacingWithADeleteNeverDeleteUnseenStock() throws Exception {
        Set<Boolean> outcomes = new HashSet<>();
        for (int round = 0; round < RACE_ROUNDS; round++) {
            jdbc.execute("TRUNCATE TABLE duck");
            long id = add("Yellow", "XSmall", "1", 1).body().get("id").asLong();
            int headStart = round - RACE_ROUNDS / 2;

            List<Reply> replies = simultaneously(21, i -> i == 10
                    ? after(-headStart, () -> send("DELETE", "/api/v1/ducks/" + id + "?version=0", null))
                    : after(headStart, () -> add("Yellow", "XSmall", "1", 1)));

            boolean deleteWon = replies.get(10).status() == 204;
            outcomes.add(deleteWon);
            assertThat(replies.get(10).status()).isIn(204, 409);
            assertThat(count("SELECT count(*) FROM duck WHERE NOT deleted")).isEqualTo(1);
            assertThat(count("SELECT sum(quantity) FROM duck")).isEqualTo(21);
            // a delete that won removed only the single unit it had seen
            assertThat(count("SELECT coalesce(sum(quantity), 0) FROM duck WHERE deleted"))
                    .isEqualTo(deleteWon ? 1 : 0);
        }
        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
    }

    /**
     * Two edits exchanging the prices of two ducks each wait for the other's index entry.
     * PostgreSQL cancels one of them, which is a conflict to retry and not an internal error.
     */
    @RepeatedTest(20)
    void swappingTwoPricesIsRefusedWithoutAnInternalError() throws Exception {
        long ten = add("Red", "Large", "10", 1).body().get("id").asLong();
        long twenty = add("Red", "Large", "20", 1).body().get("id").asLong();

        List<Reply> replies = simultaneously(2, i -> i == 0
                ? send("PUT", "/api/v1/ducks/" + ten, updateJson("20", 1, 0))
                : send("PUT", "/api/v1/ducks/" + twenty, updateJson("10", 1, 0)));

        assertThat(replies).extracting(Reply::status).isSubsetOf(409, 503);
        assertThat(jdbc.queryForList("SELECT price::text FROM duck ORDER BY id", String.class))
                .containsExactly("10.00", "20.00");
    }

    /** The same deadlock without relying on timing: the test holds one side of the cycle itself. */
    @Test
    void aDeadlockedEditIsAnsweredWith503() throws Exception {
        long ten = add("Red", "Large", "10", 1).body().get("id").asLong();
        long twenty = add("Red", "Large", "20", 1).body().get("id").asLong();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try (Connection other = connect(); Statement statement = other.createStatement()) {
            other.setAutoCommit(false);
            // only the edit may be chosen as the victim: this side does not look for deadlocks in time
            statement.execute("SET deadlock_timeout = '20s'");
            statement.execute("UPDATE duck SET price = 30 WHERE id = " + twenty);
            Future<Reply> edit = caller.submit(
                    () -> send("PUT", "/api/v1/ducks/" + ten, updateJson("20", 1, 0)));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (count("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == 0) {
                assertThat(System.nanoTime()).isLessThan(deadline);
                Thread.sleep(10);
            }

            // closes the cycle; once the edit is cancelled, its duck still has this price
            assertThatThrownBy(() -> statement.execute("UPDATE duck SET price = 10 WHERE id = " + twenty))
                    .hasMessageContaining("ux_duck_active_identity");

            assertThat(edit.get(10, TimeUnit.SECONDS).status()).isEqualTo(503);
            other.rollback();
        } finally {
            caller.shutdownNow();
        }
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
