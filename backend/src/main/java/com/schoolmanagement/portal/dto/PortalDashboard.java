package com.schoolmanagement.portal.dto;

import java.util.List;
import java.util.UUID;

/**
 * The portal's first screen (DSH-5).
 *
 * @param viewer   {@code PARENT} or {@code STUDENT}
 * @param children one card per visible child, or the student's own card
 * @param notices  how many notices are currently on this reader's board
 */
public record PortalDashboard(
        String viewer,
        List<ChildCard> children,
        int notices
) {

    /**
     * @param attendancePercentage this session to date, or null with no session
     * @param belowMinimum         attendance under the school's minimum
     * @param publishedResults     published exams with a result for this child
     * @param balanceDue           outstanding fees; null unless the reader may see fees
     */
    public record ChildCard(
            UUID id,
            String fullName,
            String className,
            String sectionName,
            String attendancePercentage,
            boolean belowMinimum,
            int publishedResults,
            String balanceDue,
            /** The portal's photo route for this child, versioned; null without a photo. */
            String photoUrl
    ) {
    }
}
