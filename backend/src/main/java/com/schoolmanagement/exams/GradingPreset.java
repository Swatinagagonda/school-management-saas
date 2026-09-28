package com.schoolmanagement.exams;

import java.math.BigDecimal;
import java.util.List;

/**
 * Ready-made grading scales a school can start from.
 *
 * <p>Applying one copies its bands into the school's own scale; after that
 * they are ordinary bands the school can edit or delete. Nothing refers back
 * to the preset, so a board revising its scale never silently changes the
 * grades on report cards a school has already printed.
 *
 * <p>Ranges are written as the boards publish them (whole numbers). Matching
 * is by minimum -- see {@link GradingService#gradeFor} -- so a percentage such
 * as 90.5 that sits between two published ranges takes the lower band.
 */
public enum GradingPreset {

    CBSE("CBSE (9-point)",
            "Nine grades with grade points. 33% is the pass mark; E1 and E2 need improvement.",
            List.of(
                    band("A1", 91, 100, "10", "Outstanding", true),
                    band("A2", 81, 90, "9", "Excellent", true),
                    band("B1", 71, 80, "8", "Very good", true),
                    band("B2", 61, 70, "7", "Good", true),
                    band("C1", 51, 60, "6", "Fair", true),
                    band("C2", 41, 50, "5", "Satisfactory", true),
                    band("D", 33, 40, "4", "Pass", true),
                    band("E1", 21, 32, null, "Needs improvement", false),
                    band("E2", 0, 20, null, "Needs improvement", false))),

    KARNATAKA_STATE("Karnataka State Board",
            "Six passing grades from A+ to C. 35% is the pass mark; below it is D.",
            List.of(
                    band("A+", 90, 100, null, "Outstanding", true),
                    band("A", 80, 89, null, "Excellent", true),
                    band("B+", 70, 79, null, "Very good", true),
                    band("B", 60, 69, null, "Good", true),
                    band("C+", 50, 59, null, "Fair", true),
                    band("C", 35, 49, null, "Pass", true),
                    band("D", 0, 34, null, "Not passed", false)));

    /** One band of a preset. */
    public record Band(String grade, BigDecimal min, BigDecimal max, BigDecimal gradePoint,
                       String remarks, boolean passing) {
    }

    private final String displayName;
    private final String description;
    private final List<Band> bands;

    GradingPreset(String displayName, String description, List<Band> bands) {
        this.displayName = displayName;
        this.description = description;
        this.bands = bands;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public List<Band> bands() {
        return bands;
    }

    private static Band band(String grade, int min, int max, String gradePoint, String remarks, boolean passing) {
        return new Band(grade, BigDecimal.valueOf(min).setScale(2), BigDecimal.valueOf(max).setScale(2),
                gradePoint == null ? null : new BigDecimal(gradePoint).setScale(2), remarks, passing);
    }
}
