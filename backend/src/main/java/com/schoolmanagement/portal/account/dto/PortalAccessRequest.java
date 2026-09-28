package com.schoolmanagement.portal.account.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Whether one guardian may see one child in the portal.
 *
 * <p>A boxed Boolean so a missing value is a validation error rather than a
 * silent {@code false}: switching a family's access off should never be the
 * accidental result of a malformed request.
 */
public record PortalAccessRequest(
        @NotNull(message = "portalAccess is required") Boolean portalAccess
) {
}
