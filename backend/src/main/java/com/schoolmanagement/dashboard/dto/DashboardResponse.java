package com.schoolmanagement.dashboard.dto;

import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;

import java.time.Instant;
import java.util.List;

/**
 * The administrator dashboard, in one call.
 *
 * <p>One aggregated request rather than seven, so the first paint needs a
 * single round trip.
 *
 * <p><strong>Every number here is a query result.</strong> Nothing is
 * hardcoded, seeded or placeholder. Where a module does not exist yet, this
 * payload says so explicitly rather than reporting a zero that looks like
 * real data -- see {@link SetupTask}.
 */
public record DashboardResponse(
        SchoolSummary school,
        SubscriptionSummary subscription,
        UsageSummary usage,
        AcademicSessionResponse currentSession,
        List<SetupTask> setupTasks
) {

    public record SchoolSummary(
            String name,
            String code,
            SchoolStatus status,
            String currency,
            String timezone,
            boolean profileComplete
    ) {
    }

    /**
     * @param daysRemainingInTrial null when the school is not on trial
     */
    public record SubscriptionSummary(
            String planCode,
            String planName,
            Integer maxStudents,
            int maxCampuses,
            Instant trialEndsAt,
            Long daysRemainingInTrial
    ) {
    }

    /** Live counts. Each is a COUNT query against the caller's tenant. */
    public record UsageSummary(
            long campuses,
            int maxCampuses,
            long activeUsers,
            long academicSessions,
            long activeStudents,
            Integer maxStudents,
            long activeStaff,
            long teachers
    ) {
    }

    /**
     * An onboarding step, with its completion state derived from real data.
     *
     * @param available false for steps whose module is not built yet, so the
     *                  UI can show them as upcoming instead of as failures
     */
    public record SetupTask(
            String key,
            String label,
            String description,
            boolean done,
            boolean available,
            String actionPath
    ) {
    }
}
