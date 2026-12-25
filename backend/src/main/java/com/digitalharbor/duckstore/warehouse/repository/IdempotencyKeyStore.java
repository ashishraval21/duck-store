package com.digitalharbor.duckstore.warehouse.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Stored outcomes of keyed requests. All methods join the caller's transaction, so a key is only
 * remembered if the work done under it commits.
 */
@Repository
public class IdempotencyKeyStore {

    /**
     * @param requestHash  fingerprint of the request first sent with the key
     * @param created      whether that request created a duck
     * @param responseBody the response it received, as JSON
     */
    public record Outcome(String requestHash, boolean created, String responseBody) {
    }

    private final JdbcClient jdbc;

    IdempotencyKeyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims a key. If another transaction has claimed it and not finished, this waits for it.
     *
     * @param key         client-chosen key
     * @param requestHash fingerprint of the request
     * @return true if the key was new and now belongs to the caller
     */
    public boolean claim(String key, String requestHash) {
        return jdbc.sql("""
                INSERT INTO idempotency_key (idempotency_key, request_hash) VALUES (?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                """).params(key, requestHash).update() == 1;
    }

    /**
     * @param key          a key claimed in this transaction
     * @param created      whether the request created a duck
     * @param responseBody the response as JSON
     */
    public void complete(String key, boolean created, String responseBody) {
        jdbc.sql("UPDATE idempotency_key SET created = ?, response_body = ? WHERE idempotency_key = ?")
                .params(created, responseBody, key)
                .update();
    }

    /**
     * @param key a key that has been claimed and committed
     * @return what happened under it
     */
    public Outcome find(String key) {
        return jdbc.sql("SELECT request_hash, created, response_body FROM idempotency_key WHERE idempotency_key = ?")
                .param(key)
                .query((row, n) -> new Outcome(row.getString(1), row.getBoolean(2), row.getString(3)))
                .single();
    }
}
