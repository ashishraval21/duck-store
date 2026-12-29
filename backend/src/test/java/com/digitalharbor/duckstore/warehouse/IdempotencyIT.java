package com.digitalharbor.duckstore.warehouse;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalharbor.duckstore.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Retried adds carrying an Idempotency-Key, against PostgreSQL. */
class IdempotencyIT extends IntegrationTest {

    private static final String TEN = duckJson("Red", "Large", "10", 100);

    private int stock() {
        return jdbc.queryForObject("SELECT coalesce(sum(quantity), 0) FROM duck", Integer.class);
    }

    @Test
    void aRetryGetsTheFirstAnswerAndAddsNothing() {
        Reply first = addWithKey("k-1", TEN);
        add("Red", "Large", "10", 1);
        Reply retry = addWithKey("k-1", duckJson("red", "large", "10.00", 100));

        assertThat(first.status()).isEqualTo(201);
        assertThat(retry).isEqualTo(first);
        assertThat(stock()).isEqualTo(101);
    }

    /** Keys are kept for ever, so a stored answer may come from a version whose response had more fields. */
    @Test
    void aRetryIsAnsweredFromAResponseStoredByAnOlderVersion() {
        Reply first = addWithKey("k-1", TEN);
        jdbc.update("UPDATE idempotency_key SET response_body = replace(response_body, '}', ',\"gone\":1}')");

        assertThat(addWithKey("k-1", TEN)).isEqualTo(first);
        assertThat(stock()).isEqualTo(100);
    }

    @Test
    void theSameKeyWithADifferentRequestIsRefused() {
        addWithKey("k-1", TEN);

        Reply reused = addWithKey("k-1", duckJson("Red", "Large", "10", 5));

        assertThat(reused.status()).isEqualTo(422);
        assertThat(reused.body().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(stock()).isEqualTo(100);
    }

    @Test
    void differentKeysAndNoKeyEachAdd() {
        addWithKey("k-1", TEN);
        addWithKey("k-2", TEN);
        add("Red", "Large", "10", 100);
        add("Red", "Large", "10", 100);

        assertThat(stock()).isEqualTo(400);
    }

    @RepeatedTest(5)
    void simultaneousRetriesAddOnceAndGetTheSameAnswer() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                calls.add(() -> addWithKey("same", TEN));
            }
            List<Reply> replies = new ArrayList<>();
            for (Future<Reply> future : pool.invokeAll(calls)) {
                replies.add(future.get());
            }

            assertThat(replies).containsOnly(replies.get(0));
            assertThat(replies.get(0).status()).isEqualTo(201);
            assertThat(stock()).isEqualTo(100);
        } finally {
            pool.shutdownNow();
        }
    }

    /** The key and the stock commit together, so a refused add leaves the key free. */
    @Test
    void aFailedAddDoesNotUseUpItsKey() {
        add("Red", "Large", "10", 1_000_000_000);
        add("Red", "Large", "10", 1_000_000_000);
        Reply overflow = addWithKey("k-1", duckJson("Red", "Large", "10", 1_000_000_000));

        Reply later = addWithKey("k-1", duckJson("Black", "Small", "1", 1));

        assertThat(overflow.status()).isEqualTo(409);
        assertThat(later.status()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "has space",
            "01234567890123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890"})
    void anUnusableKeyIsRejected(String key) {
        Reply refused = addWithKey(key, TEN);

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.body().get("errors").get(0).get("field").asText()).isEqualTo("Idempotency-Key");
        assertThat(stock()).isZero();
    }
}
