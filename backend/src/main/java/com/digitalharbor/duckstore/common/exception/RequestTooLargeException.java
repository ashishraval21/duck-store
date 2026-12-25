package com.digitalharbor.duckstore.common.exception;

import java.io.IOException;

/** Thrown while reading a body that turns out to be longer than the limit. */
public class RequestTooLargeException extends IOException {

    private static final long serialVersionUID = 1L;

    /** A new instance for the current request. */
    public RequestTooLargeException() {
        super("Request body is too large");
    }
}
