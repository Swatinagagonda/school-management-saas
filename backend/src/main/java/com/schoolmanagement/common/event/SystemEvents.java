package com.schoolmanagement.common.event;

import java.time.LocalDate;

/**
 * The things that happen elsewhere in the school and are worth telling someone
 * about (NOT-4).
 *
 * <p>Grouped in one file because they are one vocabulary: this is the complete
 * list of what the rest of the application announces. Spreading seven-line
 * records across seven files would hide that.
 *
 * <h2>Why events rather than direct calls</h2>
 *
 * <p>{@code AttendanceService} marking a register should not depend on the
 * notification module, and it does not: it publishes a fact and returns. Who
 * cares about that fact is decided entirely on the other side, by
 * {@code SystemEventListener}. The dependency points one way, and attendance
 * can be tested without a dispatcher, an audience or a channel in sight.
 *
 * <p>Every event carries {@code schoolId} even though the listener runs on the
 * same thread and could read the tenant from context. It is recorded because
 * an event is a statement of fact and "which school" is part of that fact --
 * and because the day one of these is handled off-thread, the information
 * needed to do it safely is already in the payload rather than a refactor away.
 *
 * <h2>They all reach nobody today</h2>
 *
 * <p>All three are addressed to families, and families have no accounts until
 * the portal lands (ADR-010). So each one currently resolves to zero
 * recipients and is logged as such. The plumbing is complete and tested;
 * only the audience is empty, and only {@code AudienceResolver} has to change
 * for that to stop being true.
 */
public final class SystemEvents {

    private SystemEvents() {
    }

    /**
     * A student was marked absent for a day (ATT-8).
     *
     * <p>Raised once per absent student, not once per register: "who was
     * absent" is the fact a guardian cares about, and a per-register event
     * would make the listener do the splitting.
     */
    public record StudentMarkedAbsent(Long schoolId,
                                      Long studentId,
                                      String studentName,
                                      String sectionName,
                                      LocalDate date) {
    }

    /**
     * A batch of invoices was raised.
     *
     * <p>Carries the count and the period rather than the invoices themselves.
     * A generation run for a whole school produces hundreds, and the listener
     * needs to tell each family about one -- which it will do by looking them
     * up when there is somebody to tell. Putting every invoice in the event
     * would make the payload the size of the run.
     */
    public record InvoicesGenerated(Long schoolId,
                                    int invoiceCount,
                                    String periodLabel) {
    }

    /**
     * Exam results were released to families (EXM-8).
     *
     * <p>Raised by the publish path only. Entering or correcting marks does
     * not raise it: unpublished marks are a draft, and announcing a draft is
     * how a school ends up correcting a number a parent has already seen.
     */
    public record ResultsPublished(Long schoolId,
                                   Long examId,
                                   String examName) {
    }
}
