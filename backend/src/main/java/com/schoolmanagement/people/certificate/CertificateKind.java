package com.schoolmanagement.people.certificate;

/**
 * The awards a school gives (owner, 2026-12-13). Each has its own title in our own words; a custom award carries the
 * title the office types.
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

    /** The printed title; null for a custom award, whose title the office gives. */
    public String title() {
        return title;
    }
}
