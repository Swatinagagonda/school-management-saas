package com.schoolmanagement.common.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
// Spring Boot 4 uses Jackson 3, whose packages moved from
// com.fasterxml.jackson.* to tools.jackson.*. Jackson 2 is still on the
// classpath transitively, so importing the wrong one compiles but never
// matches at runtime.
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

import java.util.List;
import java.util.UUID;

/**
 * Turns every exception into the single {@link ApiError} shape.
 *
 * <p>The rule that matters most is at the bottom: an unexpected exception is
 * logged in full, but the client receives only a generic message and a
 * correlation id. Stack traces, SQL, and internal class names never cross the
 * API boundary -- they are a free map of the system for an attacker.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Bean Validation failure on an @Valid request body. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex,
                                                     HttpServletRequest request) {
        List<ApiError.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiError.FieldError(
                        fe.getField(),
                        fe.getDefaultMessage(),
                        fe.getRejectedValue()))
                .toList();

        return ResponseEntity.badRequest()
                .body(ApiError.validation("Request validation failed", path(request), fieldErrors));
    }

    /** Bean Validation failure on a @RequestParam or @PathVariable. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex,
                                                              HttpServletRequest request) {
        List<ApiError.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(v -> new ApiError.FieldError(
                        v.getPropertyPath().toString(),
                        v.getMessage(),
                        v.getInvalidValue()))
                .toList();

        return ResponseEntity.badRequest()
                .body(ApiError.validation("Request validation failed", path(request), fieldErrors));
    }

    /**
     * Unparseable JSON, a type mismatch, or -- because
     * fail-on-unknown-properties is enabled -- an unexpected field.
     * Rejecting unknown fields blocks mass-assignment style mistakes.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex,
                                                     HttpServletRequest request) {
        String message = "Malformed request body";
        if (ex.getCause() instanceof UnrecognizedPropertyException upe) {
            message = "Unknown field: " + upe.getPropertyName();
        } else if (ex.getCause() instanceof MismatchedInputException mie && mie.getPath() != null
                && !mie.getPath().isEmpty()) {
            String field = mie.getPath().getLast().getPropertyName();
            if (field != null) {
                message = "Invalid value for field: " + field;
            }
        }
        return ResponseEntity.badRequest()
                .body(ApiError.of(400, ErrorCode.MALFORMED_REQUEST, message, path(request)));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                       HttpServletRequest request) {
        String message = "Parameter has an invalid value: " + ex.getName();
        return ResponseEntity.badRequest()
                .body(ApiError.of(400, ErrorCode.MALFORMED_REQUEST, message, path(request)));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException ex,
                                                       HttpServletRequest request) {
        String message = "Required parameter is missing: " + ex.getParameterName();
        return ResponseEntity.badRequest()
                .body(ApiError.of(400, ErrorCode.MALFORMED_REQUEST, message, path(request)));
    }

    // Security review pass 2, finding 8: these three fell through to the
    // catch-all, answering 500 "unexpected error" and writing a full stack
    // trace at ERROR for nothing more than a malformed request.

    /** 405: a method this path does not take, e.g. PATCH on /students/{id}. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex,
                                                           HttpServletRequest request) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED);
        if (ex.getSupportedHttpMethods() != null) {
            response.allow(ex.getSupportedHttpMethods().toArray(org.springframework.http.HttpMethod[]::new));
        }
        return response.body(ApiError.of(405, ErrorCode.MALFORMED_REQUEST,
                "This address does not accept " + ex.getMethod() + " requests", path(request)));
    }

    /** 415: a body in a format this endpoint does not read. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaType(HttpMediaTypeNotSupportedException ex,
                                                    HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ApiError.of(415, ErrorCode.MALFORMED_REQUEST,
                        "This request's content type is not accepted here", path(request)));
    }

    /** 400: an upload with no file in it, or not sent as a file upload at all. */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ApiError> handleMissingFile(Exception ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(ApiError.of(400, ErrorCode.MALFORMED_REQUEST, "Choose a file to upload", path(request)));
    }

    /** An upload over the server-wide limit, refused before any of our code runs. */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(org.springframework.web.multipart.MaxUploadSizeExceededException ex,
                                                   HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(ApiError.of(413, ErrorCode.VALIDATION_FAILED, "The file is too large", path(request)));
    }

    /** No handler matched the URL. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex,
                                                     HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(404, ErrorCode.RESOURCE_NOT_FOUND, "Endpoint not found", path(request)));
    }

    /** A database constraint caught something the service layer did not. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex,
                                                        HttpServletRequest request) {
        // The underlying message can contain table and column names, so it is
        // logged rather than returned to the client.
        log.warn("Data integrity violation at {}", path(request), ex);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(409, ErrorCode.DUPLICATE_RESOURCE,
                        "The operation conflicts with existing data", path(request)));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(OptimisticLockingFailureException ex,
                                                         HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(409, ErrorCode.CONCURRENT_MODIFICATION,
                        "This record was changed by someone else. Reload and try again.", path(request)));
    }

    /**
     * Authorisation failure raised by method security ({@code @PreAuthorize}).
     *
     * <p>Needed explicitly: a method-security denial is thrown from inside the
     * controller invocation, so this advice sees it before Spring Security's
     * ExceptionTranslationFilter would. Without this handler it falls through
     * to the catch-all below and a legitimate 403 is reported as a 500.
     */
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(
            org.springframework.security.access.AccessDeniedException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiError.of(403, ErrorCode.ACCESS_DENIED,
                        "You do not have permission to perform this action", path(request)));
    }

    /** Authentication failure surfacing from inside a handler. */
    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(
            org.springframework.security.core.AuthenticationException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of(401, ErrorCode.TOKEN_INVALID,
                        "Authentication is required to access this resource", path(request)));
    }

    /** Our own deliberate exceptions, which already carry status and code. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiError.of(ex.getStatus().value(), ex.getErrorCode(), ex.getMessage(), path(request)));
    }

    /**
     * Anything unanticipated.
     *
     * <p>Full detail goes to the log with a correlation id; the client gets the
     * id and nothing else.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        String correlationId = UUID.randomUUID().toString().substring(0, 8);
        log.error("Unhandled exception [correlationId={}] at {}", correlationId, path(request), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiError.internal(path(request), correlationId));
    }

    private String path(HttpServletRequest request) {
        return request.getRequestURI();
    }
}
