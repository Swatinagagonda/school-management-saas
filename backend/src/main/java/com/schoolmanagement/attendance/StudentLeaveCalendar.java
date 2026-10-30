package com.schoolmanagement.attendance;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Set;

/**
 * Which children are on approved leave on a day, so the register can show
 * them as Excused before the teacher marks it.
 *
 * <p>Asked by attendance and answered by the leave module, so attendance
 * does not depend on leave. A register cannot be marked for a day that has
 * not come, so approved leave is not written ahead into future registers: it
 * is shown here, the day the register is opened.
 */
public interface StudentLeaveCalendar {

    /** The ids of those children, among these, on approved leave that day. */
    Set<Long> onLeave(Collection<Long> studentIds, LocalDate day);
}
