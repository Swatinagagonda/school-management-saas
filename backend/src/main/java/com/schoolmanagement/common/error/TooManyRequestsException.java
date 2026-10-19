package com.schoolmanagement.common.error;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a caller has exceeded a rate limit.
 *
 * <p>Exists because the public endpoints were throwing Spring's
 * {@code ResponseStatusException(TOO_MANY_REQUESTS)}, and
 * {@link GlobalExceptionHandler} has no case for that type: it fell through
 * to the catch-all and came back as <strong>500 INTERNAL_ERROR</strong>. A
 * caller being asked to slow down was being told the server had broken, and
 * handed a correlation id to report a fault that did not exist.
 *
 * <p>{@link ErrorCode#RATE_LIMIT_EXCEEDED} had been declared since Phase 3
 * and never used. This is what uses it.
 */
public class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMIT_EXCEEDED, message);
    }

    /** The wording every rate-limited endpoint uses. */
    public static TooManyRequestsException slowDown() {
        return new TooManyRequestsException("Too many requests. Please wait a minute.");
    }
}
