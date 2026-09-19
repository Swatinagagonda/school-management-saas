package com.schoolmanagement.common.error;

import org.springframework.http.HttpStatus;

/** Thrown when creating a resource would violate a uniqueness rule. */
public class DuplicateResourceException extends ApiException {

    public DuplicateResourceException(String message) {
        super(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_RESOURCE, message);
    }

    public static DuplicateResourceException of(String resource, String field, Object value) {
        return new DuplicateResourceException(
                "%s already exists with %s '%s'".formatted(resource, field, value));
    }
}
