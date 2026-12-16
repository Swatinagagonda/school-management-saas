package com.schoolmanagement.people.certificate;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Student certificates (owner, 2026-12-13, step C1): the office issues awards it has reviewed and confirmed -- never
 * automatically -- each with its own serial number (CERT-2026-0001, per school and calendar year), the date and who
 * issued it. The issue history can be searched; a certificate is cancelled with a reason, never deleted, and its
 * serial stays used. The school wall and the campus limit apply in the database (V81); a read-only school cannot
 * issue or cancel (ReadOnlyInterceptor), but can see and reprint.
 */
@Service
public class CertificateService {

    public static final String ISSUED = "CERTIFICATE_ISSUED";
    public static final String CANCELLED = "CERTIFICATE_CANCELLED";
    /** At most this many in one confirmation: a whole school's class lists, never a runaway request. */
    public static final int MAX_AT_ONCE = 300;
    /** A custom award's name, short enough that "Certificate of …" always fits on one line (owner, 2026-12-15). */
    public static final int MAX_AWARD_NAME = 40;
    /** The one short line on a certificate saying what it is for. */
    public static final int MAX_LINE = 100;

    /**
     * One award to issue, as the office confirmed it. {@code examIds}: when Academic Excellence or Most Improved Student
     * was taken from the exam results (step C4), the exams it was worked out from, so the issue can check it again.
     */
    public record Award(UUID studentId, CertificateKind kind, String title, String reason, LocalDate periodFrom,
                        LocalDate periodTo, List<UUID> examIds) {
    }

    /** A certificate as the history shows it. */
    public record CertificateView(UUID id, UUID studentId, String studentName, String className, CertificateKind kind,
                                  String title, String reason, LocalDate periodFrom, LocalDate periodTo, String serial,
                                  LocalDate issuedOn, String issuedBy, boolean cancelled, LocalDate cancelledOn,
                                  String cancelledBy, String cancelReason) {
    }

    private final StudentCertificateRepository certificates;
    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final AuditLogService audit;
    private final JdbcTemplate jdbc;
    private final PrintLetterheadService letterheads;
    private final SchoolRepository schools;
    private final FileStorage files;
    private final AcademicSessionRepository sessions;
    private final AttendanceAwardService attendanceAwards;
    private final ExamAwardService examAwards;

    /** A PDF and the name to save it under. */
    public record CertificateFile(String fileName, byte[] pdf) {
    }

    public CertificateService(StudentCertificateRepository certificates, StudentRepository students,
                              EnrollmentRepository enrollments, UserRepository users, CurrentUser currentUser,
                              SchoolClock clock, AuditLogService audit, JdbcTemplate jdbc,
                              PrintLetterheadService letterheads, SchoolRepository schools, FileStorage files,
                              AcademicSessionRepository sessions, AttendanceAwardService attendanceAwards,
                              ExamAwardService examAwards) {
        this.certificates = certificates;
        this.students = students;
        this.enrollments = enrollments;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.audit = audit;
        this.jdbc = jdbc;
        this.letterheads = letterheads;
        this.schools = schools;
        this.files = files;
        this.sessions = sessions;
        this.attendanceAwards = attendanceAwards;
        this.examAwards = examAwards;
    }

    /**
     * Issues the awards the office confirmed, all or none: every one is checked first, then each gets the next serial.
     */
    @Transactional
    public List<CertificateView> issue(List<Award> awards) {
        TenantContext.require();
        if (awards == null || awards.isEmpty()) {
            throw new BusinessRuleException("Choose at least one student.");
        }
        if (awards.size() > MAX_AT_ONCE) {
            throw new BusinessRuleException("Issue at most " + MAX_AT_ONCE + " certificates at a time.");
        }
        LocalDate today = clock.today();
        String issuer = issuer();
        record Ready(Student student, Award award, String title, String reason) {
        }
        List<Ready> ready = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Award a : awards) {
            if (a == null || a.studentId() == null || a.kind() == null) {
                throw new BusinessRuleException("Each certificate needs a student and an award.");
            }
            Student student = students.findByUuid(a.studentId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Student", a.studentId()));
            if (student.getStatus() != StudentStatus.ACTIVE) {
                throw new BusinessRuleException(student.fullName() + " is not a current student.");
            }
            String title = title(a);
            String reason = tidy(a.reason(), MAX_LINE, "The line on the certificate");
            boolean hasPeriod = a.periodFrom() != null || a.periodTo() != null;
            if (hasPeriod && (a.periodFrom() == null || a.periodTo() == null)) {
                throw new BusinessRuleException("Give both dates of the period, or neither.");
            }
            if (hasPeriod && a.periodTo().isBefore(a.periodFrom())) {
                throw new BusinessRuleException("The period ends before it starts.");
            }
            if (hasPeriod && a.periodTo().isAfter(today)) {
                throw new BusinessRuleException("The period cannot end after today.");
            }
            if (a.kind() == CertificateKind.ATTENDANCE_100 && !hasPeriod) {
                throw new BusinessRuleException("100% Attendance needs the period it is for.");
            }
            String key = student.getId() + "|" + a.kind() + "|" + title.toLowerCase(Locale.ROOT) + "|" + a.periodFrom() + "|" + a.periodTo();
            if (!seen.add(key) || certificates.alreadyHas(student.getId(), a.kind(), title, hasPeriod,
                    hasPeriod ? a.periodFrom() : today, hasPeriod ? a.periodTo() : today)) {
                throw new BusinessRuleException(student.fullName() + " already has the certificate \"" + title + "\""
                        + (hasPeriod ? " for this period." : ". Cancel it first to issue it again."));
            }
            ready.add(new Ready(student, a, title, reason));
        }
        // 100% Attendance only for a student the attendance records show at 100% for that period (step C3).
        Map<String, List<Ready>> attendance = new java.util.LinkedHashMap<>();
        for (Ready r : ready) {
            if (r.award().kind() == CertificateKind.ATTENDANCE_100) {
                attendance.computeIfAbsent(r.award().periodFrom() + "|" + r.award().periodTo(), k -> new ArrayList<>()).add(r);
            }
        }
        for (List<Ready> group : attendance.values()) {
            Award first = group.get(0).award();
            Map<Long, AttendanceAwardService.Standing> standings = attendanceAwards.standings(
                    group.stream().map(r -> r.student().getId()).toList(), first.periodFrom(), first.periodTo());
            for (Ready r : group) {
                if (standings.get(r.student().getId()) != AttendanceAwardService.Standing.FULL) {
                    throw new BusinessRuleException(r.student().fullName()
                            + " does not have 100% attendance in the records for this period. Nothing was issued.");
                }
            }
        }
        checkExamSuggestions(ready.stream().map(r -> new Suggested(r.student(), r.award())).toList());
        Map<Long, String> classes = classNames(ready.stream().map(r -> r.student().getId()).toList());
        List<CertificateView> issued = new ArrayList<>();
        for (Ready r : ready) {
            StudentCertificate c;
            try {
                c = certificates.saveAndFlush(new StudentCertificate(r.student(), r.award().kind(), r.title(),
                        r.reason(), r.award().periodFrom(), r.award().periodTo(), r.student().fullName(),
                        classes.get(r.student().getId()), nextSerial(today.getYear()), today, issuer));
            } catch (DataIntegrityViolationException e) {
                // Issued by someone else a moment ago (V81's one-award rule): nothing of this confirmation is kept,
                // and the serials taken roll back with it, so none is skipped.
                throw new BusinessRuleException(r.student().fullName() + " already has the certificate \"" + r.title()
                        + "\". Nothing was issued; refresh and try again.");
            }
            audit.record(ISSUED, "STUDENT_CERTIFICATE", c.getUuid().toString(), null,
                    Map.of("serial", c.getSerial(), "title", c.getTitle(), "student", r.student().getUuid().toString()));
            issued.add(view(c));
        }
        return issued;
    }

    /** The issue history, newest first. Every filter may be left out. */
    @Transactional(readOnly = true)
    public PageResponse<CertificateView> history(String text, CertificateKind kind, LocalDate from, LocalDate to,
                                                 boolean withCancelled, int page, int size) {
        TenantContext.require();
        String like = text == null || text.isBlank() ? "%" : "%" + text.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return PageResponse.from(certificates.search(like,
                kind == null ? EnumSet.allOf(CertificateKind.class) : EnumSet.of(kind),
                from == null ? LocalDate.of(1900, 1, 1) : from, to == null ? LocalDate.of(9999, 12, 31) : to,
                withCancelled, PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))), this::view);
    }

    @Transactional(readOnly = true)
    public CertificateView get(UUID id) {
        return view(find(id));
    }

    /** Cancelled with a reason; it stays in the history and its serial is never used again. */
    @Transactional
    public CertificateView cancel(UUID id, String why) {
        StudentCertificate c = find(id);
        if (c.isCancelled()) {
            throw new BusinessRuleException("This certificate is already cancelled.");
        }
        String reason = tidy(why, 300, "The reason");
        if (reason == null) {
            throw new BusinessRuleException("Say why the certificate is cancelled.");
        }
        c.cancel(clock.today(), issuer(), reason);
        certificates.save(c);
        audit.record(CANCELLED, "STUDENT_CERTIFICATE", c.getUuid().toString(), Map.of("serial", c.getSerial()),
                Map.of("reason", reason));
        return view(c);
    }

    /**
     * The certificates as printed (step C2), one page each, in the order asked: the same serial, words and date as when
     * issued, so a reprint is the same certificate. A download, so a read-only school can still print. A cancelled one
     * is never printed.
     */
    @Transactional(readOnly = true)
    public CertificateFile pdf(List<UUID> ids) {
        Long schoolId = TenantContext.require();
        if (ids == null || ids.isEmpty()) {
            throw new BusinessRuleException("Choose at least one certificate to print.");
        }
        if (ids.size() > MAX_AT_ONCE) {
            throw new BusinessRuleException("Print at most " + MAX_AT_ONCE + " certificates at a time.");
        }
        List<AcademicSession> years = sessions.findAllByOrderByStartDateDesc();
        List<CertificatePdf.Printed> printed = new ArrayList<>();
        for (UUID id : new java.util.LinkedHashSet<>(ids)) {
            StudentCertificate c = find(id);
            if (c.isCancelled()) {
                throw new BusinessRuleException("Certificate " + c.getSerial() + " was cancelled, so it cannot be printed.");
            }
            printed.add(new CertificatePdf.Printed(c.getSerial(), c.getIssuedOn(), c.getIssuedBy(), c.getStudentName(),
                    c.getClassName(), c.getKind(), c.getTitle(), c.getReason(), c.getPeriodFrom(), c.getPeriodTo(),
                    yearName(years, c.getPeriodFrom(), c.getPeriodTo()),
                    yearOf(years, c.getPeriodTo() != null ? c.getPeriodTo() : c.getIssuedOn())));
        }
        // The principal's signature from the school's profile, when there is one.
        byte[] signature = schools.findById(schoolId).map(School::getSignatureUrl)
                .flatMap(key -> files.read(schoolId, key)).orElse(null);
        byte[] pdf = CertificatePdf.write(letterheads.head(), signature, printed);
        String name = printed.size() == 1 ? "Certificate-" + printed.get(0).serial() + ".pdf"
                : "Certificates-" + printed.size() + ".pdf";
        return new CertificateFile(name, pdf);
    }

    // =====================================================================

    private StudentCertificate find(UUID id) {
        return certificates.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Certificate", id));
    }

    /** The next serial for this school and year, taken in the database so two offices never get the same one. */
    private String nextSerial(int year) {
        Integer n = jdbc.queryForObject("""
                INSERT INTO certificate_counters (school_id, year, last_number) VALUES (?, ?, 1)
                ON CONFLICT (school_id, year) DO UPDATE SET last_number = certificate_counters.last_number + 1
                RETURNING last_number""", Integer.class, TenantContext.require(), year);
        return "CERT-%d-%04d".formatted(year, n);
    }

    private record Suggested(Student student, Award award) {
    }

    /**
     * An award taken from the exam results (step C4) is checked again here: the exams are published, the student is
     * still first in class (or the most improved), and the period is the exams' own. All or none.
     */
    private void checkExamSuggestions(List<Suggested> all) {
        List<Suggested> fromExams = all.stream()
                .filter(s -> s.award().examIds() != null && !s.award().examIds().isEmpty()).toList();
        if (fromExams.isEmpty()) {
            return;
        }
        Map<Long, UUID> sectionOf = new java.util.HashMap<>();
        for (Enrollment e : enrollments.findCurrentForStudents(fromExams.stream().map(s -> s.student().getId()).toList())) {
            sectionOf.putIfAbsent(e.getStudent().getId(), e.getSection().getUuid());
        }
        Map<String, ExamAwardService.Suggestions> worked = new java.util.HashMap<>();
        for (Suggested s : fromExams) {
            CertificateKind kind = s.award().kind();
            List<UUID> exams = s.award().examIds();
            String name = s.student().fullName();
            if (kind != CertificateKind.ACADEMIC_EXCELLENCE && kind != CertificateKind.MOST_IMPROVED) {
                throw new BusinessRuleException("Only Academic Excellence and Most Improved Student come from exam results.");
            }
            if (kind == CertificateKind.MOST_IMPROVED && exams.size() != 2) {
                throw new BusinessRuleException("Most Improved Student compares two exams.");
            }
            UUID section = sectionOf.get(s.student().getId());
            if (section == null) {
                throw new BusinessRuleException(name + " is not in a class this year.");
            }
            ExamAwardService.Suggestions found = worked.computeIfAbsent(kind + "|" + section + "|" + exams,
                    k -> kind == CertificateKind.ACADEMIC_EXCELLENCE ? examAwards.toppers(section, exams)
                            : examAwards.improvement(section, exams.get(0), exams.get(1)));
            boolean suggested = found.students().stream().anyMatch(r -> r.studentId().equals(s.student().getUuid())
                    && r.standing() == ExamAwardService.Standing.SUGGESTED);
            if (!suggested) {
                throw new BusinessRuleException(name + (kind == CertificateKind.ACADEMIC_EXCELLENCE
                        ? " is not first in class" : " is not the most improved in class")
                        + " in these published results. Nothing was issued.");
            }
            if (!found.from().equals(s.award().periodFrom()) || !found.to().equals(s.award().periodTo())) {
                throw new BusinessRuleException("The period must be the exams' own dates. Nothing was issued.");
            }
        }
    }

    /** The academic year's name when the period is exactly that year, so the line reads "during the academic year …". */
    private static String yearName(List<AcademicSession> years, LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            return null;
        }
        return years.stream().filter(y -> from.equals(y.getStartDate()) && to.equals(y.getEndDate()))
                .map(AcademicSession::getName).findFirst().orElse(null);
    }

    /** The school year a day falls in, by name ("2026-27"), for the line under the student's name. */
    private static String yearOf(List<AcademicSession> years, LocalDate day) {
        return years.stream().filter(y -> !day.isBefore(y.getStartDate()) && !day.isAfter(y.getEndDate()))
                .map(AcademicSession::getName).findFirst().orElse(null);
    }

    private static String title(Award a) {
        if (a.kind() != CertificateKind.CUSTOM) {
            return a.kind().title();
        }
        String typed = a.title() == null ? null : a.title().strip().replaceFirst("(?i)^certificate\\s+of\\s+", "");
        String title = tidy(typed, MAX_AWARD_NAME, "The award's name");
        if (title == null) {
            throw new BusinessRuleException("Give the custom award a name.");
        }
        return title;
    }

    private static String tidy(String text, int max, String what) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String tidy = text.strip().replaceAll("\\s+", " ");
        if (tidy.length() > max) {
            throw new BusinessRuleException(what + " is too long: keep it under " + max + " characters.");
        }
        return tidy;
    }

    private Map<Long, String> classNames(List<Long> studentIds) {
        Map<Long, String> names = new java.util.HashMap<>();
        for (Enrollment e : enrollments.findCurrentForStudents(studentIds)) {
            names.putIfAbsent(e.getStudent().getId(), e.getSchoolClass().getName() + " – " + e.getSection().getName());
        }
        return names;
    }

    private String issuer() {
        Long id = currentUser.id();
        return id == null ? "Unknown" : users.findById(id).map(u -> u.fullName()).orElse("Unknown");
    }

    private CertificateView view(StudentCertificate c) {
        return new CertificateView(c.getUuid(), c.getStudent().getUuid(), c.getStudentName(), c.getClassName(), c.getKind(),
                c.getTitle(), c.getReason(), c.getPeriodFrom(), c.getPeriodTo(), c.getSerial(), c.getIssuedOn(),
                c.getIssuedBy(), c.isCancelled(), c.getCancelledOn(), c.getCancelledBy(), c.getCancelReason());
    }
}
