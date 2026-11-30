package com.schoolmanagement.iam.access;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The switches the principal has for a school admin (owner, 2026-11-30), and which existing permissions each one
 * covers. Fees is a level (see {@link FeesLevel}); the rest are on or off.
 *
 * <p>An admin's permissions are the school admin role's, minus every permission any switch controls, plus the ones
 * of the switches that are on. A permission no switch controls is part of the basics and stays: the dashboard,
 * notices, own leave, student attendance, and the read-only student, staff, class and timetable lists.
 *
 * <p>Notes on where a permission sits: report:financial is in both Fees (view) and Reports, so either switch gives
 * it; salary (payroll) is in Staff; the parent portal, parent messages and notice board are in Settings.
 */
public enum AdminFeature {

    ADMISSIONS("Admissions", "Add, change and remove students, and the admission enquiries.",
            "student:create", "student:update", "student:delete", "enquiry:manage", "enquiry:read"),
    STAFF("Staff", "Add, change and remove staff, their documents, attendance and salary.",
            "staff:create", "staff:update", "staff:delete", "staff_document:manage", "staff_attendance:mark",
            "staff_attendance:read", "payroll:manage", "payroll:read"),
    EXAMS("Exams", "Exams, entering, correcting and publishing marks, and results.",
            "exam:manage", "marks:enter", "marks:correct", "marks:publish", "result:read"),
    REPORTS("Reports", "The academic and financial reports.",
            "report:academic", "report:financial"),
    SETTINGS("Settings", "School profile, classes and timetable setup, parent portal and messages, notices, and sign-in accounts.",
            "school:configure", "academics:manage", "timetable:manage", "messaging:manage", "notice:manage",
            "portal:manage", "user:manage"),
    ID_CARDS("ID cards", "Print and design the ID cards.",
            "id_card:bulk", "id_card:design"),
    AI("AI", "Switch AI on or off, save the school's key and set the limit.",
            "ai:configure");

    private final String label;
    private final String description;
    private final Set<String> permissions;

    AdminFeature(String label, String description, String... permissions) {
        this.label = label;
        this.description = description;
        this.permissions = Set.copyOf(List.of(permissions));
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public Set<String> permissions() {
        return permissions;
    }

    /** How much of Fees an admin has. Each level includes the one before it. */
    public enum FeesLevel {
        NONE("Off", "No fee screens."),
        VIEW("View", "See fee bills, receipts and the finance dashboard."),
        COLLECT("Collect", "View, and take payments, waive and reverse fees."),
        SETUP("Change setup", "Collect, and set up fees, make and void bills, expenses and online payments.");

        private static final Set<String> VIEW_PERMISSIONS = Set.of("invoice:read", "dashboard:finance", "report:financial");
        private static final Set<String> COLLECT_PERMISSIONS = Set.of("fee:collect", "fee:waive", "fee:reverse");
        private static final Set<String> SETUP_PERMISSIONS = Set.of("fee:manage", "fee:generate", "invoice:void",
                "expense:manage", "payment_gateway:manage");

        private final String label;
        private final String description;

        FeesLevel(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public String label() {
            return label;
        }

        public String description() {
            return description;
        }

        /** What this level gives. */
        public Set<String> permissions() {
            Set<String> given = new LinkedHashSet<>();
            if (compareTo(VIEW) >= 0) {
                given.addAll(VIEW_PERMISSIONS);
            }
            if (compareTo(COLLECT) >= 0) {
                given.addAll(COLLECT_PERMISSIONS);
            }
            if (compareTo(SETUP) >= 0) {
                given.addAll(SETUP_PERMISSIONS);
            }
            return given;
        }

        /** Every permission Fees controls, at any level. */
        static Set<String> all() {
            return SETUP.permissions();
        }
    }

    /** Every permission any switch controls. What is not here is the basics. */
    public static Set<String> controlled() {
        Set<String> all = new LinkedHashSet<>(FeesLevel.all());
        for (AdminFeature feature : values()) {
            all.addAll(feature.permissions);
        }
        return all;
    }

    /**
     * The permissions an admin ends up with: the role's, without anything a switch controls, with what the
     * switches that are on give back. Never more than the role has.
     */
    public static Set<String> effective(Collection<String> rolePermissions, Collection<AdminFeature> on, FeesLevel fees) {
        Set<String> controlled = controlled();
        Set<String> kept = new LinkedHashSet<>();
        for (String permission : rolePermissions) {
            if (!controlled.contains(permission)) {
                kept.add(permission);
            }
        }
        List<String> given = new ArrayList<>(fees.permissions());
        on.forEach(feature -> given.addAll(feature.permissions));
        for (String permission : given) {
            if (rolePermissions.contains(permission)) {
                kept.add(permission);
            }
        }
        return kept;
    }
}
