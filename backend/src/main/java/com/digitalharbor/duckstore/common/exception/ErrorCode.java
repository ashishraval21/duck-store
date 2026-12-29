package com.digitalharbor.duckstore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Machine-readable error codes of the API. Clients branch on the code, not on the message text,
 * so codes are part of the public contract. Errors raised by the framework itself carry the name of
 * their HTTP status instead: {@code BAD_REQUEST}, {@code NOT_FOUND}, {@code METHOD_NOT_ALLOWED},
 * {@code NOT_ACCEPTABLE} and {@code UNSUPPORTED_MEDIA_TYPE}.
 */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    DUCK_NOT_FOUND(HttpStatus.NOT_FOUND),
    PRICE_NOT_FOUND(HttpStatus.NOT_FOUND),
    DUPLICATE_DUCK(HttpStatus.CONFLICT),
    STALE_VERSION(HttpStatus.CONFLICT),
    AMBIGUOUS_PRICE(HttpStatus.CONFLICT),
    QUANTITY_LIMIT_EXCEEDED(HttpStatus.CONFLICT),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    /**
     * @return the HTTP status this code is reported with
     */
    public HttpStatus status() {
        return status;
    }
}
