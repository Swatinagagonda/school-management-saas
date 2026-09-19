package com.schoolmanagement.common.error;

import org.springframework.http.HttpStatus;

/**
 * Base class for exceptions that map to a deliberate HTTP response.
 *
 * <p>Carrying the status and {@link ErrorCode} on the exception keeps the
 * decision next to the business rule that made it, rather than buried in a
 * long if/else chain inside the exception handler.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode errorCode;

    protected ApiException(HttpStatus status, ErrorCode errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
