package com.schoolmanagement.people.certificate;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.Exam;
import com.schoolmanagement.exams.ExamRepository;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.print.CombinedResultService;
import com.schoolmanagement.exams.print.ExamPrints;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Awards suggested from exam results (owner, 2026-12-15, step C4). Read only: the office ticks and confirms; the issue
 * checks again.
 *
 * <ul>
 *   <li>Topper: first in the section. One exam: the marksheet's own section rank. Several exams of this school year:
 *       the combined result card's figures, each exam counted by its weightage, ranked the same way (standard
 *       competition ranking). Ties share first place and are all suggested.</li>
 *   <li>Published exams only. An incomplete result (a paper marked Absent, or no marks) has no rank and is never
 *       suggested.</li>
 *   <li>Most Improved: two published exams; the biggest rise in percentage, ties shown; a student without a complete
 *       result in both is left out.</li>
 *   <li>Only current Active students are suggested; a student who already has that certificate for the same period
 *       shows as such.</li>
 * </ul>
 * The section is looked up through its class, so a branch admin cannot reach another campus's class (campus limit).
 */
@Service
public class ExamAwardService {

    public enum Standing { SUGGESTED, NOT_SUGGESTED, INCOMPLETE, ALREADY_HAS }

    public record ExamOption(UUID id, String name, LocalDate startDate, LocalDate endDate, String weightage) {
    }

    public record Row(UUID studentId, String studentName, String admissionNumber, String percentage, Integer rank,
                      String before, String rise, Standing standing, String line) {
    }

    /** Toppers or the most improved, for one class: the period the certificates will carry, and each student. */
    public record Suggestions(String className, List<ExamOption> exams, LocalDate from, LocalDate to,
                              List<Row> students) {
    }

    private record Student(UUID uuid, String name, String admissionNumber) {
    }

    private static final int MAX_LINE = CertificateService.MAX_LINE;

    private final JdbcTemplate jdbc;
    private final ExamRepository exams;
    private final ResultService results;
    private final CombinedResultService combined;
    private final AcademicStructureService academics;
    private final StudentCertificateRepository certificates;
    private final SchoolClock clock;

    public ExamAwardService(JdbcTemplate jdbc, ExamRepository exams, ResultService results,
                            CombinedResultService combined, AcademicStructureService academics,
                            StudentCertificateRepository certificates, SchoolClock clock) {
        this.jdbc = jdbc;
        this.exams = exams;
        this.results = results;
        this.combined = combined;
        this.academics = academics;
        this.certificates = certificates;
        this.clock = clock;
    }

    /** The published exams this class sat this school year, oldest first. */
    @Transactional(readOnly = true)
    public List<ExamOption> exams(UUID sectionId) {
        long classId = visibleClass(sectionId);
        AcademicSession session = academics.requireCurrentSession();
        return exams.findPublishedForClass(session.getId(), classId).stream()
                .sorted(Comparator.comparing(Exam::getStartDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ExamAwardService::option).toList();
    }

    /** Academic Excellence: first place in the section, on one exam or several combined by weightage. */
    @Transactional(readOnly = true)
    public Suggestions toppers(UUID sectionId, List<UUID> examIds) {
        visibleClass(sectionId);
        List<Exam> chosen = published(examIds);
        if (chosen.isEmpty()) {
            throw new BusinessRuleException("Choose at least one published exam.");
        }
        LocalDate from = chosen.stream().map(Exam::getStartDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate to = end(chosen);

        // Each student's percentage and whether they are ranked, as the marksheet or the combined card shows it.
        Map<UUID, String> percent = new HashMap<>();
        Map<UUID, Integer> rank = new HashMap<>();
        String className;
        if (chosen.size() == 1) {
            var cls = results.classResults(chosen.get(0).getUuid(), sectionId);
            className = cls.className() + " – " + cls.sectionName();
            for (StudentResultResponse r : cls.results()) {
                percent.put(r.studentId(), r.percentage());
                if (r.outcome().ranked() && r.sectionRank() != null) {
                    rank.put(r.studentId(), r.sectionRank());
                }
            }
        } else {
            ExamPrints.CombinedResult card = combined.combined(sectionId, examIds, null);
            className = card.className() + " – " + card.sectionName();
            List<ExamPrints.CombinedCard> ranked = new ArrayList<>();
            for (ExamPrints.CombinedCard c : card.cards()) {
                percent.put(c.studentId(), c.percentage());
                if (c.outcome().ranked()) {
                    ranked.add(c);
                }
            }
            ranked.sort(Comparator.comparing((ExamPrints.CombinedCard c) -> new BigDecimal(c.percentage())).reversed());
            int position = 0;
            BigDecimal previous = null;
            for (int i = 0; i < ranked.size(); i++) {
                BigDecimal p = new BigDecimal(ranked.get(i).percentage());
                if (previous == null || p.compareTo(previous) != 0) {
                    position = i + 1;
                    previous = p;
                }
                rank.put(ranked.get(i).studentId(), position);
            }
        }

        String line = line("for securing first place in class in the " + names(chosen),
                "for securing first place in class in the examinations");
        Map<UUID, Student> active = active(percent.keySet());
        Map<UUID, Long> ids = ids(active.keySet());
        List<Row> rows = new ArrayList<>();
        for (Student s : active.values()) {
            Integer r = rank.get(s.uuid());
            Standing standing;
            if (r == null) {
                standing = Standing.INCOMPLETE;
            } else if (r != 1) {
                standing = Standing.NOT_SUGGESTED;
            } else if (certificates.alreadyHas(ids.get(s.uuid()), CertificateKind.ACADEMIC_EXCELLENCE,
                    CertificateKind.ACADEMIC_EXCELLENCE.title(), true, from, to)) {
                standing = Standing.ALREADY_HAS;
            } else {
                standing = Standing.SUGGESTED;
            }
            rows.add(new Row(s.uuid(), s.name(), s.admissionNumber(), percent.get(s.uuid()), r, null, null, standing, line));
        }
        rows.sort(Comparator.comparing(Row::rank, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Row::studentName));
        return new Suggestions(className, chosen.stream().map(ExamAwardService::option).toList(), from, to, rows);
    }

    /** Most Improved: the biggest rise in percentage from the earlier exam to the later one. */
    @Transactional(readOnly = true)
    public Suggestions improvement(UUID sectionId, UUID firstId, UUID secondId) {
        visibleClass(sectionId);
        if (firstId == null || secondId == null || firstId.equals(secondId)) {
            throw new BusinessRuleException("Choose two different published exams.");
        }
        List<Exam> pair = new ArrayList<>(published(List.of(firstId, secondId)));
        pair.sort(Comparator.comparing(Exam::getStartDate));
        Exam earlier = pair.get(0);
        Exam later = pair.get(1);

        Map<UUID, BigDecimal> before = new HashMap<>();
        Map<UUID, BigDecimal> after = new HashMap<>();
        Set<UUID> everyone = new HashSet<>();
        String className = null;
        for (Exam exam : pair) {
            var cls = results.classResults(exam.getUuid(), sectionId);
            className = cls.className() + " – " + cls.sectionName();
            for (StudentResultResponse r : cls.results()) {
                everyone.add(r.studentId());
                if (r.outcome().ranked()) {
                    (exam == earlier ? before : after).put(r.studentId(), new BigDecimal(r.percentage()));
                }
            }
        }
        Map<UUID, Student> active = active(everyone);
        Map<UUID, Long> ids = ids(active.keySet());
        BigDecimal best = null;
        for (UUID s : active.keySet()) {
            if (before.containsKey(s) && after.containsKey(s)) {
                BigDecimal rise = after.get(s).subtract(before.get(s));
                best = best == null || rise.compareTo(best) > 0 ? rise : best;
            }
        }
        LocalDate from = earlier.getStartDate();
        LocalDate to = end(List.of(later));
        List<Row> rows = new ArrayList<>();
        for (Student s : active.values()) {
            BigDecimal b = before.get(s.uuid());
            BigDecimal a = after.get(s.uuid());
            if (b == null || a == null) {
                rows.add(new Row(s.uuid(), s.name(), s.admissionNumber(), a == null ? null : a.toPlainString(), null,
                        b == null ? null : b.toPlainString(), null, Standing.INCOMPLETE, null));
                continue;
            }
            BigDecimal rise = a.subtract(b);
            Standing standing;
            if (best == null || best.signum() <= 0 || rise.compareTo(best) != 0) {
                standing = Standing.NOT_SUGGESTED;
            } else if (certificates.alreadyHas(ids.get(s.uuid()), CertificateKind.MOST_IMPROVED,
                    CertificateKind.MOST_IMPROVED.title(), true, from, to)) {
                standing = Standing.ALREADY_HAS;
            } else {
                standing = Standing.SUGGESTED;
            }
            String line = line("for the greatest improvement in class, from " + b.toPlainString() + "% in the "
                    + earlier.getName() + " to " + a.toPlainString() + "% in the " + later.getName(),
                    "for the greatest improvement in class, from " + b.toPlainString() + "% to " + a.toPlainString() + "%");
            rows.add(new Row(s.uuid(), s.name(), s.admissionNumber(), a.toPlainString(), null, b.toPlainString(),
                    rise.toPlainString(), standing, line));
        }
        rows.sort(Comparator.comparing((Row r) -> r.rise() == null ? null : new BigDecimal(r.rise()),
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Row::studentName));
        return new Suggestions(className, pair.stream().map(ExamAwardService::option).toList(), from, to, rows);
    }

    // =====================================================================

    /** The section's class id, if this user can see the class (another campus's class is not found). */
    long visibleClass(UUID sectionId) {
        if (sectionId == null) {
            throw new BusinessRuleException("Choose a class.");
        }
        return jdbc.query("""
                SELECT c.id FROM sections s JOIN school_classes c ON c.id = s.class_id
                 WHERE s.uuid = ? AND s.school_id = ?""", (rs, n) -> rs.getLong(1), sectionId, TenantContext.require())
                .stream().findFirst().orElseThrow(() -> ResourceNotFoundException.of("Class", sectionId));
    }

    /** Published exams of this school year, each once. */
    private List<Exam> published(List<UUID> examIds) {
        if (examIds == null) {
            return List.of();
        }
        AcademicSession session = academics.requireCurrentSession();
        List<Exam> out = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(examIds)) {
            Exam exam = exams.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Exam", id));
            if (!exam.isPublished()) {
                throw new BusinessRuleException("The results of " + exam.getName() + " are not published yet.");
            }
            if (!exam.getSession().getId().equals(session.getId())) {
                throw new BusinessRuleException(exam.getName() + " is from another school year.");
            }
            out.add(exam);
        }
        return out;
    }

    /** The last exam day, never after today (a certificate's period never ends in the future). */
    private LocalDate end(List<Exam> chosen) {
        LocalDate last = chosen.stream().map(e -> e.getEndDate() != null ? e.getEndDate() : e.getStartDate())
                .max(LocalDate::compareTo).orElseThrow();
        LocalDate today = clock.today();
        return last.isAfter(today) ? today : last;
    }

    /** Current Active students among these, in name order. */
    private Map<UUID, Student> active(Set<UUID> students) {
        Map<UUID, Student> out = new java.util.LinkedHashMap<>();
        if (students.isEmpty()) {
            return out;
        }
        jdbc.query("""
                SELECT uuid, first_name || ' ' || last_name AS name, admission_number FROM students
                 WHERE school_id = ? AND uuid = ANY (?) AND status = 'ACTIVE' AND deleted_at IS NULL
                 ORDER BY first_name, last_name""",
                rs -> {
                    UUID id = rs.getObject("uuid", UUID.class);
                    out.put(id, new Student(id, rs.getString("name"), rs.getString("admission_number")));
                }, TenantContext.require(), students.toArray(UUID[]::new));
        return out;
    }

    private Map<UUID, Long> ids(Set<UUID> students) {
        Map<UUID, Long> out = new HashMap<>();
        if (!students.isEmpty()) {
            jdbc.query("SELECT uuid, id FROM students WHERE school_id = ? AND uuid = ANY (?)",
                    rs -> {
                        out.put(rs.getObject("uuid", UUID.class), rs.getLong("id"));
                    }, TenantContext.require(), students.toArray(UUID[]::new));
        }
        return out;
    }

    private static String names(List<Exam> chosen) {
        List<String> names = chosen.stream().sorted(Comparator.comparing(Exam::getStartDate)).map(Exam::getName).toList();
        return names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    /** The suggested line, or the shorter one when it would not fit the certificate. */
    private static String line(String wanted, String shorter) {
        return wanted.length() <= MAX_LINE ? wanted : shorter.length() <= MAX_LINE ? shorter : shorter.substring(0, MAX_LINE);
    }

    private static ExamOption option(Exam e) {
        return new ExamOption(e.getUuid(), e.getName(), e.getStartDate(), e.getEndDate(), e.getWeightage().toPlainString());
    }
}
