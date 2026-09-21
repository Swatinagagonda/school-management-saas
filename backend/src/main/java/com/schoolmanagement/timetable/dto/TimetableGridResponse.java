package com.schoolmanagement.timetable.dto;

import java.util.List;

/**
 * Everything one weekly grid needs, in one response (TTB-4).
 *
 * <p>Deliberately returns the two AXES and a FLAT list of entries rather than
 * a pre-pivoted two-dimensional array. The flat list is what the data actually
 * is; the grid is a way of looking at it. Pivoting on the server would bake one
 * orientation into the API, and the section view (periods down, days across)
 * and the phone layout (grouped by day) want different ones from the same data.
 *
 * @param scope        SECTION or TEACHER, so a shared component knows which it has
 * @param scopeName    "Grade 5 - A", or the teacher's name
 * @param workingDays  the school's actual week, from attendance settings --
 *                     a Friday-Saturday weekend is normal in this market, so a
 *                     hardcoded Monday-Friday grid would be wrong out of the box
 * @param slots        the bell schedule, in bell order; breaks included
 * @param entries      every scheduled lesson in scope, unordered by the client's
 *                     concerns
 * @param unstaffed    how many entries have no teacher yet, so the UI can say so
 *                     without counting
 */
public record TimetableGridResponse(
        Scope scope,
        String scopeId,
        String scopeName,
        String sessionName,
        List<Short> workingDays,
        List<PeriodSlotResponse> slots,
        List<TimetableEntryResponse> entries,
        int unstaffed
) {

    public enum Scope {
        SECTION,
        TEACHER
    }
}
