package com.schoolmanagement.iam.access;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The switches the principal has for a school admin, and which existing permissions each one covers.
 *
 * <p>Owner, 2026-11-30: whole features. Owner, 2026-12-01: smaller switches in groups, like the video the owner
 * sent (V66 turned each admin's old switches into the new ones, so nobody gained or lost anything). Fees is now
 * switches of its own, not a level.
 *
 * <p>An admin's permissions are the school admin role's, minus every permission any switch controls, plus the ones
 * of the switches that are on. A permission no switch controls is part of the basics and stays: the dashboard,
 * notices, own leave, verifying a staff card, and the read-only student, staff, class and timetable lists. Student
 * attendance and approving leave became switches on 2026-12-06 (V77), off for a new admin.
 *
 * <p>Owner, 2026-12-01 (V68): a General group first, "Dashboard details", one choice of three: Full school figures,
 * Self collection, or No money figures (neither on). The two that give something cannot both be on.
 *
 * <p>A permission may sit under two switches (invoice:read under every fee switch, report:financial under View fees
 * and Reports); either one gives it. Promotion and a student leaving use student:update, so they come with
 * "Add and edit students".
 */
public enum AdminFeature {

    // General: Dashboard details, a choice (neither on is "No money figures")
    DASHBOARD_FULL(Group.GENERAL, "Full school figures",
            "The school's income and expenses, dues and the charts on the dashboard.",
            "dashboard:finance"),
    DASHBOARD_SELF(Group.GENERAL, "Self collection",
            "Only the fees this admin collected: today, this month and this year.",
            "dashboard:own_collection"),

    // Fees & money
    FEES_VIEW(Group.FEES, "View fees", "Fee bills, receipts and daily collection.",
            "invoice:read", "report:financial"),
    FEES_COLLECT(Group.FEES, "Collect fees", "Take fee payments.",
            "fee:collect", "invoice:read"),
    FEES_EDIT_PAYMENTS(Group.FEES, "Edit or delete payments", "Waive fees and reverse a payment.",
            "fee:waive", "fee:reverse", "invoice:read"),
    FEES_SETUP(Group.FEES, "Fee setup", "Fee heads and plans, making and voiding bills, and online payments.",
            "fee:manage", "fee:generate", "invoice:void", "payment_gateway:manage", "invoice:read"),
    EXPENSES(Group.FEES, "Expenses", "Record the school's expenses.",
            "expense:manage"),
    STAFF_SALARY(Group.FEES, "Staff salary", "Salary setup and monthly salary slips.",
            "payroll:manage", "payroll:read"),

    // Students
    ADMISSIONS(Group.STUDENTS, "Add and edit students", "Admissions, changing details, promotion and leaving.",
            "student:create", "student:update"),
    REMOVE_STUDENTS(Group.STUDENTS, "Remove students", "Remove a student record added by mistake.",
            "student:delete"),
    ENQUIRIES(Group.STUDENTS, "Enquiries", "Admission enquiries.",
            "enquiry:manage", "enquiry:read"),
    /** Owner, 2026-12-06 (V77): no longer always on; admins at the time kept it. */
    STUDENT_ATTENDANCE(Group.STUDENTS, "Student attendance", "Mark and see student attendance.",
            "attendance:mark", "attendance:read"),
    /** Owner, 2026-12-13 (V81): off for every admin until the principal turns it on. */
    CERTIFICATES(Group.STUDENTS, "Certificates", "Issue, reprint and cancel student certificates.",
            "certificate:read", "certificate:issue"),
    /** Owner, 2026-12-16 (V86): off for every admin until the principal turns it on. */
    STUDENT_PERFORMANCE(Group.STUDENTS, "Student performance", "See attendance and published results by class (read-only).",
            "performance:read"),

    // Staff
    STAFF_RECORDS(Group.STAFF, "Staff records", "Add, change and remove staff, and their documents.",
            "staff:create", "staff:update", "staff:delete", "staff_document:manage"),
    STAFF_ATTENDANCE(Group.STAFF, "Staff attendance", "Mark and see staff attendance.",
            "staff_attendance:mark", "staff_attendance:read"),
    /** Owner, 2026-12-06 (V77): no longer always on; admins at the time kept it. */
    APPROVE_LEAVE(Group.STAFF, "Approve leave", "Approve or turn down staff leave.",
            "leave:approve"),
    /** Owner, 2026-12-15 (V82): off for every admin until the principal turns it on. */
    HIRING(Group.STAFF, "Hiring", "Candidates, interview rounds, hiring letters and joining.",
            "hiring:manage"),
    /** Owner, 2026-12-15 (V82): its own switch, off for every admin until the principal turns it on. */
    HIRING_PAY(Group.STAFF, "Hiring: offered pay", "See and set the pay offered to a candidate.",
            "hiring:pay"),

    // Exams
    EXAMS(Group.EXAMS, "Exams", "Make exams, and see results.",
            "exam:manage", "result:read"),
    MARKS(Group.EXAMS, "Enter marks", "Enter and correct marks.",
            "marks:enter", "marks:correct"),
    PUBLISH_RESULTS(Group.EXAMS, "Publish results", "Publish results to parents and students.",
            "marks:publish"),

    // School
    REPORTS(Group.SCHOOL, "Reports", "The academic and financial reports.",
            "report:academic", "report:financial"),
    MESSAGES(Group.SCHOOL, "Notices and messages", "Send notices and parent messages, and the parent portal.",
            "notice:manage", "messaging:manage", "portal:manage"),
    TIMETABLE(Group.SCHOOL, "Timetable", "Make and change the timetable.",
            "timetable:manage"),
    SETTINGS(Group.SCHOOL, "Settings", "School profile, classes and sessions, and staff sign-in accounts.",
            "school:configure", "academics:manage", "user:manage", "user:read"),
    ID_CARDS(Group.SCHOOL, "ID cards", "Print and design the ID cards.",
            "id_card:bulk", "id_card:design"),
    /** Owner, 2026-12-24 (V91): bus tracking; off for every admin until the principal turns it on. */
    TRANSPORT(Group.SCHOOL, "Transport", "Buses, routes, stops and which stop each child uses.",
            "transport:manage"),
    AI(Group.SCHOOL, "AI", "Switch AI on or off, save the school's key and set the limit.",
            "ai:configure");

    /** The headings the switches are shown under, in order. */
    public enum Group {
        GENERAL("General"),
        FEES("Fees & money"),
        STUDENTS("Students"),
        STAFF("Staff"),
        EXAMS("Exams"),
        SCHOOL("School");

        private final String label;

        Group(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final Group group;
    private final String label;
    private final String description;
    private final Set<String> permissions;

    AdminFeature(Group group, String label, String description, String... permissions) {
        this.group = group;
        this.label = label;
        this.description = description;
        this.permissions = Set.copyOf(List.of(permissions));
    }

    public Group group() {
        return group;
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

    /** They change things for every campus, so a branch admin ("Admin of" one campus) never has them (2026-12-01). */
    public static final Set<AdminFeature> WHOLE_SCHOOL = Set.of(SETTINGS, AI);

    /** Dashboard details: one choice, so these two are never both on. */
    public static final Set<AdminFeature> DASHBOARD_CHOICES = Set.of(DASHBOARD_FULL, DASHBOARD_SELF);

    /**
     * Switches a school's first admin does not get with everything else (owner: certificates 2026-12-13, hiring
     * 2026-12-15): off for every admin until the principal turns them on.
     */
    public static final Set<AdminFeature> PRINCIPAL_TURNS_ON = Set.of(CERTIFICATES, HIRING, HIRING_PAY, STUDENT_PERFORMANCE, TRANSPORT);

    /**
     * Everything an admin can have at once: every switch, and Full school figures for the dashboard; not the ones only
     * the principal turns on.
     */
    public static Set<AdminFeature> everything() {
        Set<AdminFeature> all = java.util.EnumSet.allOf(AdminFeature.class);
        all.remove(DASHBOARD_SELF);
        all.removeAll(PRINCIPAL_TURNS_ON);
        return all;
    }

    /** Every permission any switch controls. What is not here is the basics. */
    public static Set<String> controlled() {
        Set<String> all = new LinkedHashSet<>();
        for (AdminFeature feature : values()) {
            all.addAll(feature.permissions);
        }
        return all;
    }

    /**
     * The permissions an admin ends up with: the role's, without anything a switch controls, with what the
     * switches that are on give back. Never more than the role has.
     */
    public static Set<String> effective(Collection<String> rolePermissions, Collection<AdminFeature> on) {
        Set<String> controlled = controlled();
        Set<String> kept = new LinkedHashSet<>();
        for (String permission : rolePermissions) {
            if (!controlled.contains(permission)) {
                kept.add(permission);
            }
        }
        List<String> given = new ArrayList<>();
        on.forEach(feature -> given.addAll(feature.permissions));
        for (String permission : given) {
            if (rolePermissions.contains(permission)) {
                kept.add(permission);
            }
        }
        return kept;
    }
}
