package com.digitalharbor.duckstore.warehouse.service;

import com.digitalharbor.duckstore.common.exception.BusinessException;
import com.digitalharbor.duckstore.common.exception.ErrorCode;
import com.digitalharbor.duckstore.warehouse.dto.AddDuckRequest;
import com.digitalharbor.duckstore.warehouse.dto.DuckResponse;
import com.digitalharbor.duckstore.warehouse.repository.IdempotencyKeyStore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes an add safe to repeat. The first request with a key does the work and records its answer;
 * later ones with the same key and content receive that answer and change nothing.
 */
@Service
public class IdempotentAddService {

    private final DuckService ducks;
    private final IdempotencyKeyStore keys;
    private final ObjectMapper json;

    IdempotentAddService(DuckService ducks, IdempotencyKeyStore keys, ObjectMapper json) {
        this.ducks = ducks;
        this.keys = keys;
        this.json = json;
    }

    /**
     * @param key     client-chosen key, or null to add unconditionally
     * @param request validated stock to add
     * @return the outcome of the first request made with this key
     * @throws BusinessException {@code IDEMPOTENCY_KEY_REUSED} if the key belongs to a different
     *                           request; otherwise as {@link DuckService#add}
     */
    @Transactional
    public DuckService.AddResult add(String key, AddDuckRequest request) {
        if (key == null) {
            return ducks.add(request);
        }
        String hash = fingerprint(request);
        if (!keys.claim(key, hash)) {
            return replay(keys.find(key), hash);
        }
        DuckService.AddResult result = ducks.add(request);
        keys.complete(key, result.created(), write(result.duck()));
        return result;
    }

    private DuckService.AddResult replay(IdempotencyKeyStore.Outcome outcome, String hash) {
        if (!outcome.requestHash().equals(hash)) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "This Idempotency-Key was already used for a different request");
        }
        try {
            return new DuckService.AddResult(json.readValue(outcome.responseBody(), DuckResponse.class),
                    outcome.created());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored response cannot be read", e);
        }
    }

    private String write(DuckResponse duck) {
        try {
            return json.writeValueAsString(duck);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Response cannot be stored", e);
        }
    }

    /** Built from the parsed values, so "10" and "10.00", or "red" and "Red", are the same request. */
    private static String fingerprint(AddDuckRequest request) {
        String canonical = String.join("|", request.color().name(), request.size().name(),
                request.price().stripTrailingZeros().toPlainString(), request.quantity().toString());
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
