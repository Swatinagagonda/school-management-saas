package com.schoolmanagement.platform.admin;

/**
 * Who may use a Super Admin endpoint (owner, 2026-11-07): an account that
 * belongs to no school AND holds platform:manage. Both, so that a school role
 * given that permission by mistake still cannot reach another school's data.
 */
public final class PlatformAccess {

    /** For {@code @PreAuthorize} on every Super Admin controller. */
    public static final String SUPER_ADMIN = "hasAuthority('platform:manage') and principal.platformUser";

    private PlatformAccess() {
    }
}
