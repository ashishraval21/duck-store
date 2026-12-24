package com.digitalharbor.duckstore.common.exception;

import java.util.Map;

/**
 * A request that is well formed but cannot be fulfilled. Carries an {@link ErrorCode} and optional
 * details, so services stay independent of HTTP response types.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;
    private final transient Map<String, Object> details;

    /**
     * @param code    what went wrong
     * @param message explanation that is safe to show to API clients
     */
    public BusinessException(ErrorCode code, String message) {
        this(code, message, Map.of());
    }

    /**
     * @param code    what went wrong
     * @param message explanation that is safe to show to API clients
     * @param details extra response properties, for example the conflicting prices
     */
    public BusinessException(ErrorCode code, String message, Map<String, Object> details) {
        super(message);
        this.code = code;
        this.details = Map.copyOf(details);
    }

    /**
     * @return the error code
     */
    public ErrorCode code() {
        return code;
    }

    /**
     * @return extra response properties, possibly empty
     */
    public Map<String, Object> details() {
        return details;
    }
}
