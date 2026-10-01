package com.schoolmanagement.reports.dto;

import java.util.List;

/**
 * A report as the catalogue describes it (DSH-7).
 *
 * <p>The catalogue is the contract: it lists what can be run, what each one
 * needs, and which permission it costs. The hub renders itself from this, so
 * a user is only ever offered reports they may actually run -- the filtering
 * happens once, on the server, rather than being reimplemented in the client
 * where it would be a display convenience rather than a control.
 *
 * @param id          the slug used in the URL
 * @param name        the title shown in the hub
 * @param description one line on what the report answers
 * @param category    groups the hub's list; also which permission family applies
 * @param permission  the authority required to run it
 * @param parameters  the inputs, in the order they should be shown
 */
public record ReportDefinition(
        String id,
        String name,
        String description,
        Category category,
        String permission,
        List<ReportParameterSpec> parameters
) {

    public enum Category {
        ACADEMIC,
        FINANCIAL,
        STAFF
    }
}
