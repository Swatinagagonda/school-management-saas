package com.schoolmanagement.common.error;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a requested resource does not exist -- <em>or does not belong to
 * the caller's school</em>.
 *
 * <p>Those two cases are deliberately indistinguishable. Returning 403 for a
 * record owned by another tenant would confirm that the record exists, which
 * is an information leak. Tenant-scoped lookups filter by school first, so a
 * foreign id simply is not found.
 */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public static ResourceNotFoundException of(String resource, Object identifier) {
        return new ResourceNotFoundException("%s not found: %s".formatted(resource, identifier));
    }
}
