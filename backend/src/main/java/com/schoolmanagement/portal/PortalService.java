package com.schoolmanagement.portal;

import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.NoticeService;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.exams.ExamRepository;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.InvoiceStatus;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.portal.dto.PortalChild;
import com.schoolmanagement.portal.dto.PortalDashboard;
import com.schoolmanagement.portal.dto.PortalExam;
import com.schoolmanagement.portal.dto.PortalNotice;
import com.schoolmanagement.portal.dto.PortalPayment;
import com.schoolmanagement.portal.dto.PortalProfile;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.timetable.TimetableService;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the portal reads, and nothing it computes itself.
 *
 * <p>A facade: every figure comes from the service that owns it --
 * attendance from {@link AttendanceService}, results (and the rule that an
 * unpublished exam does not exist for a family) from {@link ResultService},
 * fees from {@link InvoiceService} and {@link PaymentService}, the timetable
 * from {@link TimetableService}, the board from {@link NoticeService}. This
 * class adds only two things: it passes those services a student that
 * {@link PortalAccessResolver} verified, and never one the request named;
 * and it trims their answers to what a family should read.
 *
 * <p>Parent reads take a child id and resolve it first; student reads take no
 * id at all. The two share the private methods below, so a parent and a
 * student looking at the same child see the same numbers.
 */
@Service
@Transactional(readOnly = true)
public class PortalService {

    /** Invoice states that still expect money. */
    private static final Set<InvoiceStatus> OUTSTANDING =
            Set.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);

    /** Window when there is no current session to measure attendance against. */
    private static final int FALLBACK_ATTENDANCE_DAYS = 30;

    private static final String FEES_PERMISSION = "portal:fees";

    private final PortalAccessResolver access;
    private final AcademicSessionRepository sessions;
    private final EnrollmentRepository enrollments;
    private final ExamRepository exams;
    private final AttendanceService attendanceService;
    private final ResultService resultService;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;
    private final TimetableService timetableService;
    private final com.schoolmanagement.homework.HomeworkService homeworkService;
    private final NoticeService noticeService;
    private final CurrentUser currentUser;
    private final StudentService studentService;
    private final SchoolClock schoolClock;

    public PortalService(PortalAccessResolver access,
                         AcademicSessionRepository sessions,
                         EnrollmentRepository enrollments,
                         ExamRepository exams,
                         AttendanceService attendanceService,
                         ResultService resultService,
                         InvoiceService invoiceService,
                         PaymentService paymentService,
                         TimetableService timetableService,
                         com.schoolmanagement.homework.HomeworkService homeworkService,
                         NoticeService noticeService,
                         CurrentUser currentUser,
                         StudentService studentService,
                         SchoolClock schoolClock) {
        this.access = access;
        this.sessions = sessions;
        this.enrollments = enrollments;
        this.exams = exams;
        this.attendanceService = attendanceService;
        this.resultService = resultService;
        this.invoiceService = invoiceService;
        this.paymentService = paymentService;
        this.timetableService = timetableService;
        this.homeworkService = homeworkService;
        this.noticeService = noticeService;
        this.currentUser = currentUser;
        this.studentService = studentService;
        this.schoolClock = schoolClock;
    }

    // =====================================================================
    // Parent: a child id, always resolved first
    // =====================================================================

    public List<PortalChild> children() {
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        return access.children().stream()
                .map(link -> {
                    Optional<Enrollment> enrollment = enrollmentOf(link.getStudent(), session);
                    return new PortalChild(link.getStudent().getUuid(), link.getStudent().fullName(),
                            enrollment.map(e -> e.getSchoolClass().getName()).orElse(null),
                            enrollment.map(e -> e.getSection().getName()).orElse(null),
                            link.getStudent().getStatus(), link.getRelationship());
                })
                .toList();
    }

    public PortalProfile child(UUID childId) {
        StudentGuardian link = access.child(childId);
        return profile(link.getStudent(), link.getRelationship());
    }

    public AttendanceSummaryResponse childAttendance(UUID childId, LocalDate from, LocalDate to) {
        return attendance(access.child(childId).getStudent(), from, to);
    }

    public List<PortalExam> childResults(UUID childId) {
        return publishedExams(access.child(childId).getStudent());
    }

    /** One child's progress this year (step P5): only their own; no rank, no class average. */
    @Transactional(readOnly = true)
    public com.schoolmanagement.portal.dto.PortalProgress childProgress(UUID childId) {
        return progress(access.child(childId).getStudent());
    }

    public StudentResultResponse childResult(UUID childId, UUID examId) {
        return result(access.child(childId).getStudent(), examId);
    }

    /** Parents only (D1); the controller also requires {@code portal:fees}. */
    public List<InvoiceSummary> childInvoices(UUID childId) {
        return invoices(access.child(childId).getStudent());
    }

    /** Parents only (D1); the controller also requires {@code portal:fees}. */
    public List<PortalPayment> childPayments(UUID childId) {
        return paymentService.forStudent(access.child(childId).getStudent().getUuid()).stream()
                .map(PortalService::toPortalPayment)
                .toList();
    }

    public TimetableGridResponse childTimetable(UUID childId) {
        return timetable(access.child(childId).getStudent());
    }

    /** A child's homework: their own section's only, soonest due first (owner, 2026-11-06). */
    public List<com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse> childHomework(UUID childId) {
        return homework(access.child(childId).getStudent());
    }

    public com.schoolmanagement.homework.dto.HomeworkDtos.FileContent childHomeworkFile(UUID childId, UUID fileId) {
        return homeworkFile(access.child(childId).getStudent(), fileId);
    }

    // =====================================================================
    // Student: no id, ever
    // =====================================================================

    public PortalProfile me() {
        return profile(access.self(), null);
    }

    public AttendanceSummaryResponse myAttendance(LocalDate from, LocalDate to) {
        return attendance(access.self(), from, to);
    }

    /** The signed-in student's own progress this year (step P5). */
    @Transactional(readOnly = true)
    public com.schoolmanagement.portal.dto.PortalProgress myProgress() {
        return progress(access.self());
    }

    public List<PortalExam> myResults() {
        return publishedExams(access.self());
    }

    public StudentResultResponse myResult(UUID examId) {
        return result(access.self(), examId);
    }

    public TimetableGridResponse myTimetable() {
        return timetable(access.self());
    }

    public List<com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse> myHomework() {
        return homework(access.self());
    }

    public com.schoolmanagement.homework.dto.HomeworkDtos.FileContent myHomeworkFile(UUID fileId) {
        return homeworkFile(access.self(), fileId);
    }

    // =====================================================================
    // Shared
    // =====================================================================

    /**
     * The portal home's "Due tomorrow" card: homework due on the next school day (days off and holidays
     * skipped), for each visible child, or the student's own. Children with nothing due are left out.
     */
    public com.schoolmanagement.homework.dto.HomeworkDtos.DueNext homeworkDueNext() {
        boolean parent = currentUser.has(PortalAccessResolver.PARENT_PERMISSION);
        List<Student> subjects = parent
                ? access.children().stream().map(StudentGuardian::getStudent).toList()
                : List.of(access.self());
        LocalDate due = homeworkService.nextSchoolDay(null);
        List<com.schoolmanagement.homework.dto.HomeworkDtos.ChildDue> children = subjects.stream()
                .map(student -> new com.schoolmanagement.homework.dto.HomeworkDtos.ChildDue(
                        student.getUuid(), student.fullName(),
                        homework(student).stream()
                                .filter(h -> h.dueOn().equals(due))
                                .map(h -> new com.schoolmanagement.homework.dto.HomeworkDtos.DueItem(
                                        h.subjectName(), h.body().strip().split("\\R", 2)[0]))
                                .toList()))
                .filter(c -> !c.items().isEmpty())
                .toList();
        return new com.schoolmanagement.homework.dto.HomeworkDtos.DueNext(due, children);
    }

    /** One card per visible child for a parent; the student's own card for a student. */
    public PortalDashboard dashboard() {
        boolean fees = currentUser.has(FEES_PERMISSION);
        boolean parent = currentUser.has(PortalAccessResolver.PARENT_PERMISSION);

        List<Student> subjects = parent
                ? access.children().stream().map(StudentGuardian::getStudent).toList()
                : List.of(access.self());

        List<PortalDashboard.ChildCard> cards = subjects.stream()
                .map(student -> card(student, fees, !parent))
                .toList();

        return new PortalDashboard(parent ? "PARENT" : "STUDENT", cards, notices().size());
    }

    /**
     * The board for this reader: everyone's notices, their side of the
     * portal's, and those for a class or section their children are in now.
     */
    public List<PortalNotice> notices() {
        boolean parent = currentUser.has(PortalAccessResolver.PARENT_PERMISSION);
        boolean student = currentUser.has(PortalAccessResolver.STUDENT_PERMISSION);

        List<Student> subjects = parent
                ? access.children().stream().map(StudentGuardian::getStudent).toList()
                : List.of(access.self());

        Set<Long> classIds = new HashSet<>();
        Set<Long> sectionIds = new HashSet<>();
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        for (Student subject : subjects) {
            enrollmentOf(subject, session)
                    .filter(enrollment -> enrollment.getStatus() == EnrollmentStatus.ENROLLED)
                    .ifPresent(enrollment -> {
                        classIds.add(enrollment.getSchoolClass().getId());
                        sectionIds.add(enrollment.getSection().getId());
                    });
        }

        return noticeService.portalBoard(parent, student, classIds, sectionIds).stream()
                .map(PortalService::toPortalNotice)
                .toList();
    }

    // =====================================================================
    // Reads on a verified student
    // =====================================================================

    /**
     * A child's photo, for a parent who may see the child (the same check as
     * every other child page); not found otherwise, indistinguishably.
     */
    @Transactional(readOnly = true)
    public Optional<StudentService.Photo> childPhoto(UUID childId) {
        return studentService.photo(access.child(childId).getStudent().getUuid());
    }

    /** The signed-in student's own photo. */
    @Transactional(readOnly = true)
    public Optional<StudentService.Photo> myPhoto() {
        return studentService.photo(access.self().getUuid());
    }

    /**
     * Where the caller fetches this student's photo: a parent through the
     * child's route, the student through their own. Versioned, so a new photo
     * is never hidden by a cached old one. Null without a photo.
     */
    private static String photoPath(Student student, boolean self) {
        return com.schoolmanagement.common.storage.ImageUpload.apiPath(
                self ? "/portal/me/photo" : "/portal/children/" + student.getUuid() + "/photo", student.getPhotoUrl());
    }

    private PortalProfile profile(Student student, Relationship relationship) {
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        Optional<Enrollment> enrollment = enrollmentOf(student, session);
        return new PortalProfile(student.getUuid(), student.getAdmissionNumber(),
                student.getFirstName(), student.getLastName(), student.fullName(),
                student.getDateOfBirth(), student.getGender(), student.getStatus(),
                // The portal's own route, never the storage key.
                photoPath(student, relationship == null),
                session.map(AcademicSession::getName).orElse(null),
                enrollment.map(e -> e.getSchoolClass().getName()).orElse(null),
                enrollment.map(e -> e.getSection().getName()).orElse(null),
                enrollment.map(Enrollment::getRollNumber).orElse(null),
                relationship);
    }

    /**
     * Attendance over the requested window, defaulting to this session so
     * far. The range rules (order, maximum length) are
     * {@link AttendanceService}'s own.
     */
    private AttendanceSummaryResponse attendance(Student student, LocalDate from, LocalDate to) {
        LocalDate[] window = defaultWindow();
        return attendanceService.summary(student.getUuid(),
                from == null ? window[0] : from,
                to == null ? window[1] : to);
    }

    /**
     * One child's progress this year (step P5): attendance, and their own percentage and marks subject by subject in
     * each published exam, oldest first. The rank and any class figure the result carries are left out here, so they
     * never reach a family.
     */
    private com.schoolmanagement.portal.dto.PortalProgress progress(Student student) {
        AttendanceSummaryResponse days = attendance(student, null, null);
        List<com.schoolmanagement.portal.dto.PortalProgress.Exam> list = new java.util.ArrayList<>();
        for (PortalExam exam : publishedExams(student).stream()
                .sorted(java.util.Comparator.comparing(PortalExam::startDate)).toList()) {
            StudentResultResponse r = result(student, exam.id());
            boolean any = r.subjectsPassed() + r.subjectsFailed() > 0;
            list.add(new com.schoolmanagement.portal.dto.PortalProgress.Exam(exam.id(), exam.name(), exam.startDate(),
                    any ? r.percentage() : null,
                    r.subjects().stream().map(p -> new com.schoolmanagement.portal.dto.PortalProgress.Subject(
                            p.subjectName(), p.marksObtained(), p.maxMarks(), p.absent(),
                            p.absent() || p.marksObtained() == null ? null : p.passed())).toList()));
        }
        return new com.schoolmanagement.portal.dto.PortalProgress(
                days.countedDays() > 0 ? days.percentage() : null, days.minimumPercentage(), days.belowMinimum(), list);
    }

    /** Published exams the student's class sat this session. */
    private List<PortalExam> publishedExams(Student student) {
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        return enrollmentOf(student, session)
                .map(enrollment -> exams.findPublishedForClass(
                        session.orElseThrow().getId(), enrollment.getSchoolClass().getId()))
                .orElse(List.of())
                .stream()
                .map(exam -> new PortalExam(exam.getUuid(), exam.getName(), exam.getExamType(),
                        exam.getStartDate(), exam.getEndDate(), exam.getPublishedAt()))
                .toList();
    }

    /**
     * One result, through {@link ResultService}, which refuses an unpublished
     * exam with a 404 to anyone who is not staff. A portal account is never
     * staff, so that rule holds here without being restated.
     */
    private StudentResultResponse result(Student student, UUID examId) {
        return resultService.studentResult(examId, student.getUuid());
    }

    /** Issued bills only: a draft is the office's working, not a bill. */
    private List<InvoiceSummary> invoices(Student student) {
        return invoiceService.forStudent(student.getUuid()).stream()
                .filter(invoice -> invoice.status() != InvoiceStatus.DRAFT)
                .toList();
    }

    /** Homework set for the student's own section this year; none when they are not in a class. */
    private List<com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse> homework(Student student) {
        return enrollmentOf(student, sessions.findByCurrentTrue())
                .filter(e -> e.getStatus() == EnrollmentStatus.ENROLLED)
                .map(e -> homeworkService.forSection(e.getSection()))
                .orElse(List.of());
    }

    /** An attachment, only when its homework was set for the student's own section. */
    private com.schoolmanagement.homework.dto.HomeworkDtos.FileContent homeworkFile(Student student, UUID fileId) {
        Enrollment enrollment = enrollmentOf(student, sessions.findByCurrentTrue())
                .filter(e -> e.getStatus() == EnrollmentStatus.ENROLLED)
                .orElseThrow(() -> new ResourceNotFoundException("No homework for this student"));
        return homeworkService.fileForSection(fileId, enrollment.getSection());
    }

    /** The section timetable, while the student is placed in one this session. */
    private TimetableGridResponse timetable(Student student) {
        Enrollment enrollment = enrollmentOf(student, sessions.findByCurrentTrue())
                .filter(e -> e.getStatus() == EnrollmentStatus.ENROLLED)
                .orElseThrow(() -> new ResourceNotFoundException("No timetable this session"));
        return timetableService.forSection(enrollment.getSection().getUuid());
    }

    private PortalDashboard.ChildCard card(Student student, boolean fees, boolean self) {
        Optional<Enrollment> enrollment = enrollmentOf(student, sessions.findByCurrentTrue());
        AttendanceSummaryResponse attendance = attendance(student, null, null);

        String balance = null;
        if (fees) {
            balance = invoices(student).stream()
                    .filter(invoice -> OUTSTANDING.contains(invoice.status()))
                    .map(invoice -> new BigDecimal(invoice.balanceAmount()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .toPlainString();
        }

        return new PortalDashboard.ChildCard(student.getUuid(), student.fullName(),
                enrollment.map(e -> e.getSchoolClass().getName()).orElse(null),
                enrollment.map(e -> e.getSection().getName()).orElse(null),
                attendance.countedDays() == 0 ? null : attendance.percentage(),
                attendance.belowMinimum(),
                publishedExams(student).size(),
                balance,
                photoPath(student, self));
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Optional<Enrollment> enrollmentOf(Student student, Optional<AcademicSession> session) {
        return session.flatMap(s -> enrollments.findByStudentIdAndSessionId(student.getId(), s.getId()));
    }

    /** This session from its first day to today, within its dates; else the last 30 days. */
    private LocalDate[] defaultWindow() {
        // The school's today, not the server's: between midnight and 05:30
        // IST the server in UTC is still on yesterday. It also gives a test
        // somewhere to stand -- this window is session-start-to-today, so
        // without a clock to pin there is no way to test what it does deep
        // into a session.
        LocalDate today = schoolClock.today();
        return sessions.findByCurrentTrue()
                .map(session -> {
                    LocalDate end = today.isAfter(session.getEndDate()) ? session.getEndDate() : today;
                    LocalDate start = session.getStartDate();
                    return new LocalDate[]{start, end.isBefore(start) ? start : end};
                })
                .orElse(new LocalDate[]{today.minusDays(FALLBACK_ATTENDANCE_DAYS), today});
    }

    private static PortalPayment toPortalPayment(PaymentResponse payment) {
        return new PortalPayment(payment.id(), payment.receiptNumber(), payment.amount(), payment.method(),
                payment.referenceNumber(), payment.paymentDate(), payment.status(), payment.reversal(),
                payment.reversalOfReceipt());
    }

    private static PortalNotice toPortalNotice(NoticeResponse notice) {
        return new PortalNotice(notice.id(), notice.title(), notice.content(), notice.pinned(),
                notice.publishFrom(), notice.publishedAt());
    }
}
