package com.schoolmanagement.dashboard.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Every section's register for one day: the dashboard's class-wise table.
 *
 * @param rows in class order, then section name
 */
public record ClassBoard(LocalDate date, List<Row> rows, Totals totals) {

    /**
     * @param present   present, late or half day: in school
     * @param leave     excused absence
     * @param notMarked enrolled students with no mark for the day
     */
    public record Row(UUID sectionId, String className, String sectionName, long strength,
                      long present, long absent, long leave, long notMarked) {
    }

    public record Totals(long strength, long present, long absent, long leave, long notMarked) {
    }
}
