package com.schoolmanagement.common.event;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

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
 * <h2>Each is about particular students, and says which</h2>
 *
 * <p>All three are addressed to families, and each carries enough to name
 * exactly which families: an absence names its student, an invoice run names
 * the students it billed, a publication names its exam. The listener resolves
 * those to the students' own portal-enabled guardians and nobody else. An
 * event that only said "something happened to some families" could be
 * delivered only by telling all of them.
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
                                      UUID studentUuid,
                                      String studentName,
                                      String sectionName,
                                      LocalDate date) {
    }

    /**
     * A batch of invoices was raised.
     *
     * <p>Carries the ids of the students billed <em>in this run</em>, not
     * the invoices and not the billing period. Not the invoices, because a
     * whole-school run raises hundreds and the listener needs only who to
     * tell. And not the period, because a period does not identify a run:
     * generation is re-runnable (FEE-5), and a second run for the same month
     * bills only the students the first one missed. Looking recipients up by
     * period would tell every family billed that month about a run that only
     * billed three of them.
     */
    public record InvoicesGenerated(Long schoolId,
                                    int invoiceCount,
                                    String periodLabel,
                                    List<Long> studentIds) {

        public InvoicesGenerated {
            studentIds = List.copyOf(studentIds);
        }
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

    /**
     * A mark on a published exam was corrected (a school admin, with a
     * reason). Addressed to the same family members as {@link ResultsPublished}
     * was, for this one student: they saw the old result.
     */
    public record ResultCorrected(Long schoolId,
                                  Long examId,
                                  String examName,
                                  Long studentId,
                                  String subjectName) {
    }

    // =====================================================================
    // Leave: addressed to staff, not families. Each names the one person who
    // asked, so the listener can tell them and leave them out of the deciders.
    // =====================================================================

    /** A member of staff asked for leave; whoever decides should hear of it. */
    public record StaffLeaveRequested(Long schoolId,
                                      Long leaveId,
                                      UUID leaveUuid,
                                      Long requesterUserId,
                                      String staffName,
                                      String dates,
                                      String leaveType) {
    }

    /** Their leave was approved or rejected; the person who asked should hear of it. */
    public record StaffLeaveDecided(Long schoolId,
                                    Long leaveId,
                                    Long requesterUserId,
                                    boolean approved,
                                    String dates,
                                    String note) {
    }

    /**
     * A parent asked for a child's leave. {@code classTeacherUserId} decides;
     * null when the class teacher is away or missing, so the principal does.
     */
    public record StudentLeaveRequested(Long schoolId,
                                        Long leaveId,
                                        UUID leaveUuid,
                                        Long classTeacherUserId,
                                        String studentName,
                                        String className,
                                        String dates,
                                        String leaveType) {
    }

    /** A child's leave was decided; the parent who asked hears of it in the portal. */
    public record StudentLeaveDecided(Long schoolId,
                                      Long leaveId,
                                      Long parentUserId,
                                      UUID studentUuid,
                                      String studentName,
                                      boolean approved,
                                      String dates,
                                      String note) {
    }

    /** Approved leave was called off; the person who approved it should hear of it. */
    public record LeaveCancelled(Long schoolId,
                                 Long leaveId,
                                 UUID leaveUuid,
                                 Long approverUserId,
                                 String name,
                                 String dates,
                                 boolean student) {
    }
}
