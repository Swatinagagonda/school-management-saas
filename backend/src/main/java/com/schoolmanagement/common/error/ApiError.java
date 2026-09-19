package com.schoolmanagement.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * The single error shape returned by every endpoint in this API.
 *
 * <p>One shape everywhere means the frontend needs exactly one error handler.
 *
 * <p>{@code fieldErrors} is present only for validation failures.
 * {@code correlationId} is present only on 5xx responses: it ties the client's
 * report to the full stack trace in the server log, which is deliberately
 * <strong>not</strong> sent to the client.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        Instant timestamp,
        int status,
        ErrorCode error,
        String message,
        String path,
        String correlationId,
        List<FieldError> fieldErrors
) {

    /** A single field-level validation failure. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FieldError(String field, String message, Object rejectedValue) {
    }

    public static ApiError of(int status, ErrorCode error, String message, String path) {
        return new ApiError(Instant.now(), status, error, message, path, null, null);
    }

    public static ApiError validation(String message, String path, List<FieldError> fieldErrors) {
        return new ApiError(Instant.now(), 400, ErrorCode.VALIDATION_FAILED, message, path, null, fieldErrors);
    }

    public static ApiError internal(String path, String correlationId) {
        return new ApiError(
                Instant.now(),
                500,
                ErrorCode.INTERNAL_ERROR,
                "An unexpected error occurred. Please quote the correlation id when reporting this.",
                path,
                correlationId,
                null);
    }
}
