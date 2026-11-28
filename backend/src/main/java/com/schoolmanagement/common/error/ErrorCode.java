package com.schoolmanagement.common.error;

/**
 * Stable, machine-readable error codes.
 * <p>
 * The frontend switches on these. Unlike the human-readable {@code message},
 * a code must not change once released -- treat it as part of the API contract.
 */
public enum ErrorCode {

    VALIDATION_FAILED,
    MALFORMED_REQUEST,
    RESOURCE_NOT_FOUND,
    DUPLICATE_RESOURCE,
    BUSINESS_RULE_VIOLATION,
    CONCURRENT_MODIFICATION,

    // Reserved for Phase 3 (authentication) and Phase 4 (multi-tenancy).
    INVALID_CREDENTIALS,
    TOKEN_EXPIRED,
    TOKEN_INVALID,
    ACCOUNT_LOCKED,
    ACCOUNT_SUSPENDED,
    SCHOOL_SUSPENDED,
    ACCESS_DENIED,
    /**
     * The account is signed in but still holds a password someone else chose.
     * Only the endpoints needed to replace it answer until it is replaced.
     */
    PASSWORD_CHANGE_REQUIRED,
    PLAN_LIMIT_EXCEEDED,
    /** The AI could not help this time: switched off, limit reached, refused or the service is down. */
    AI_UNAVAILABLE,
    /** The request held something that must not leave the school (a phone number, an email, an Aadhaar number). */
    AI_BLOCKED,
    /** The school's plan ended and the grace days passed: it can read and download, not change (2026-11-07). */
    SCHOOL_READ_ONLY,
    RATE_LIMIT_EXCEEDED,

    INTERNAL_ERROR
}
