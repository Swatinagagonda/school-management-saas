package com.schoolmanagement.dashboard.dto;

import java.util.List;
import java.util.UUID;

/**
 * One billing month's fees per section, for the class-wise table. Separate
 * from {@link ClassBoard} because it needs a finance permission.
 *
 * @param month  yyyy-MM
 * @param totals the sum of the rows, worked out on the server to the paisa
 */
public record ClassFees(String month, List<Row> rows, Row totals) {

    /** @param sectionId null on the totals row */
    public record Row(UUID sectionId, String className, String sectionName,
                      String billed, String paid, String balance) {
    }
}
