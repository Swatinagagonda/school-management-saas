package com.schoolmanagement.people.certificate;

/**
 * The awards a school gives (owner, 2026-12-13). Each has its own name in our own words; a custom award carries the
 * name the office types.
 */
public enum CertificateKind {
    ATTENDANCE_100("100% Attendance"),
    STUDENT_OF_CLASS("Student of the Class"),
    ACADEMIC_EXCELLENCE("Academic Excellence"),
    MOST_IMPROVED("Most Improved Student"),
    GOOD_CITIZENSHIP("Good Citizenship"),
    CUSTOM(null);

    private final String title;

    CertificateKind(String title) {
        this.title = title;
    }

    /** The award's name; null for a custom award, whose name the office gives. */
    public String title() {
        return title;
    }

    /**
     * The certificate's title, the same for every award (owner, 2026-12-15): "Certificate of" and the award's name, with
     * Student of the Class as a "Certificate of Honour". Built from the saved award name only, so a reprint shows the
     * same title as the original; change these words only for certificates not yet issued.
     */
    public String heading(String awardName) {
        return this == STUDENT_OF_CLASS ? "Certificate of Honour: Student of the Class" : "Certificate of " + awardName;
    }
}
