package com.schoolmanagement.common.error;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a request is syntactically valid but violates a domain rule --
 * for example deleting a student who has payment history, or marking
 * attendance for a future date.
 *
 * <p>422 rather than 400: the request was well-formed, the <em>state</em> is
 * what makes it unacceptable.
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        // Spring Framework 7 renamed UNPROCESSABLE_ENTITY to UNPROCESSABLE_CONTENT
        // (RFC 9110 terminology). Same 422 status, current name.
        super(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
