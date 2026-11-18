package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.admin.PlatformDtos.EndingSoon;
import com.schoolmanagement.platform.admin.PlatformDtos.HistoryEntry;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolDetail;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolRow;
import com.schoolmanagement.platform.admin.PlatformDtos.TrialPreview;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolIds;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import com.schoolmanagement.platform.subscription.SubscriptionEvent;
import com.schoolmanagement.platform.subscription.SubscriptionEventRepository;
import com.schoolmanagement.platform.subscription.SubscriptionState;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Super Admin, Schools (owner, 2026-11-07): the list, one school's page, and
 * the changes the Super Admin makes -- each one written to the school's
 * history with who and when. Never touches a school's own records: student
 * counts are read inside each school's own boundary, one school at a time.
 */
@Service
public class PlatformSchoolService {

    static final ZoneId PLATFORM_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @PersistenceContext
    private EntityManager em;

    private final SchoolRepository schools;
    private final PlanRepository plans;
    private final UserRepository users;
    private final StudentRepository students;
    private final SubscriptionEventRepository events;
    private final PlatformSettingsService settings;
    private final CurrentUser currentUser;
    private final TransactionTemplate tx;
    private final PlatformPaymentService payments;

    public PlatformSchoolService(SchoolRepository schools, PlanRepository plans, UserRepository users,
                                 StudentRepository students, SubscriptionEventRepository events,
                                 PlatformSettingsService settings, CurrentUser currentUser, PlatformTransactionManager transactions,
                                 PlatformPaymentService payments) {
        this.schools = schools;
        this.plans = plans;
        this.users = users;
        this.students = students;
        this.events = events;
        this.settings = settings;
        this.currentUser = currentUser;
        // Its own transaction per school, so the school's boundary is set when it begins.
        this.tx = new TransactionTemplate(transactions);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.tx.setReadOnly(true);
        this.payments = payments;
    }

    // =====================================================================
    // The list
    // =====================================================================

    /**
     * @param search   a school ID (SCH007), part of the name, or part of an admin's email
     * @param phase    TRIAL, ACTIVE, EXPIRED (includes read-only) or SUSPENDED; null for all
     * @param hideTest leave out the schools the automated tests made
     */
    public PageResponse<SchoolRow> list(String search, SubscriptionState.Phase phase, boolean hideTest, int page, int size) {
        int grace = settings.current().getGraceDays();
        LocalDate today = LocalDate.now(PLATFORM_ZONE);
        // The demo school is never listed or counted (owner, 2026-11-09).
        StringBuilder where = new StringBuilder(" where s.demo = false");
        Map<String, Object> params = new HashMap<>();
        if (hideTest) {
            where.append(" and s.test = false");
        }
        String q = search == null ? "" : search.trim();
        if (!q.isEmpty()) {
            Optional<Long> number = SchoolIds.parse(q);
            if (number.isPresent()) {
                where.append(" and s.schoolNumber = :number");
                params.put("number", number.get());
            } else {
                where.append(" and (lower(s.name) like :q or exists (select 1 from User u where u.schoolId = s.id"
                        + " and lower(u.email) like :q))");
                params.put("q", "%" + q.toLowerCase(Locale.ROOT) + "%");
            }
        }
        if (phase != null) {
            Instant now = Instant.now();
            switch (phase) {
                case SUSPENDED -> where.append(" and s.status in ('SUSPENDED', 'CANCELLED')");
                case TRIAL -> {
                    where.append(" and s.status = 'TRIAL' and (s.trialEndsAt is null or s.trialEndsAt >= :now)");
                    params.put("now", now);
                }
                case ACTIVE -> {
                    where.append(" and s.status in ('ACTIVE', 'PAST_DUE') and (s.paidUntil is null or s.paidUntil >= :today)");
                    params.put("today", today);
                }
                case EXPIRED, READ_ONLY -> {
                    where.append(" and ((s.status = 'TRIAL' and s.trialEndsAt < :now)"
                            + " or (s.status in ('ACTIVE', 'PAST_DUE') and s.paidUntil < :today))");
                    params.put("now", now);
                    params.put("today", today);
                }
            }
        }
        int safeSize = Math.clamp(size, 1, 100);
        int safePage = Math.max(0, page);
        TypedQuery<School> rows = em.createQuery("select s from School s join fetch s.plan" + where
                + " order by s.schoolNumber desc", School.class);
        TypedQuery<Long> count = em.createQuery("select count(s) from School s" + where, Long.class);
        params.forEach((k, v) -> {
            rows.setParameter(k, v);
            count.setParameter(k, v);
        });
        List<School> found = rows.setFirstResult(safePage * safeSize).setMaxResults(safeSize).getResultList();
        long total = count.getSingleResult();
        List<SchoolRow> content = rows(found, today, grace);
        int totalPages = (int) Math.ceil(total / (double) safeSize);
        return new PageResponse<>(content, safePage, safeSize, total, totalPages, safePage == 0,
                safePage >= totalPages - 1);
    }

    /** Schools whose trial or paid period ends within the warning days, soonest first. Test schools left out. */
    @Transactional(readOnly = true)
    public List<EndingSoon> endingSoon() {
        int warning = settings.current().getWarningDays();
        int grace = settings.current().getGraceDays();
        LocalDate today = LocalDate.now(PLATFORM_ZONE);
        LocalDate until = today.plusDays(warning);
        List<School> candidates = em.createQuery("select s from School s join fetch s.plan where s.test = false and s.demo = false"
                        + " and ((s.status = 'TRIAL' and s.trialEndsAt >= :from and s.trialEndsAt < :to)"
                        + " or (s.status in ('ACTIVE', 'PAST_DUE') and s.paidUntil >= :today and s.paidUntil <= :until))",
                        School.class)
                .setParameter("from", today.atStartOfDay(PLATFORM_ZONE).toInstant())
                .setParameter("to", until.plusDays(1).atStartOfDay(PLATFORM_ZONE).toInstant())
                .setParameter("today", today)
                .setParameter("until", until)
                .getResultList();
        List<SchoolRow> rows = rows(candidates, today, grace);
        List<EndingSoon> out = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            SchoolRow row = rows.get(i);
            SubscriptionState state = SubscriptionState.of(candidates.get(i), today, grace);
            out.add(new EndingSoon(row, state.endsOn(), state.daysLeft() == null ? 0 : state.daysLeft(),
                    candidates.get(i).getStatus() == SchoolStatus.TRIAL ? "Trial" : "Paid plan"));
        }
        out.sort((a, b) -> a.endsOn().compareTo(b.endsOn()));
        return out;
    }

    // =====================================================================
    // One school
    // =====================================================================

    @Transactional(readOnly = true)
    public SchoolDetail detail(UUID id) {
        School school = find(id);
        int grace = settings.current().getGraceDays();
        LocalDate today = LocalDate.now(PLATFORM_ZONE);
        SchoolRow row = rows(List.of(school), today, grace).getFirst();
        SubscriptionState state = SubscriptionState.of(school, today, grace);
        List<HistoryEntry> history = events.findBySchoolIdOrderByDoneAtDescIdDesc(school.getId()).stream()
                .map(e -> new HistoryEntry(e.getAction(), e.getDetail(), e.getDoneBy(), e.getDoneAt()))
                .toList();
        return new SchoolDetail(row, school.getPhone(), school.getCity(), school.getCreatedAt(),
                school.getPlatformNotes(), state.readOnlyFrom(), history, payments.forSchool(school));
    }

    @Transactional(readOnly = true)
    public TrialPreview trialPreview(UUID id, int days) {
        School school = find(id);
        LocalDate current = trialEnd(school);
        return new TrialPreview(current, trialBase(current).plusDays(days));
    }

    /** Gives a trial, or extends it, by N days from its end (or from today when it already ended). */
    @Transactional
    public SchoolDetail extendTrial(UUID id, int days) {
        School school = find(id);
        if (school.getStatus() == SchoolStatus.ACTIVE && school.getPaidUntil() != null
                && !school.getPaidUntil().isBefore(LocalDate.now(PLATFORM_ZONE))) {
            throw new BusinessRuleException("This school has paid until " + DAY.format(school.getPaidUntil())
                    + "; it does not need a trial.");
        }
        if (school.getStatus() == SchoolStatus.SUSPENDED) {
            throw new BusinessRuleException("Reactivate the school first.");
        }
        LocalDate before = trialEnd(school);
        LocalDate newEnd = trialBase(before).plusDays(days);
        school.setStatus(SchoolStatus.TRIAL);
        // The trial runs to the end of its last day, in the school's own time.
        school.setTrialEndsAt(newEnd.plusDays(1).atStartOfDay(SubscriptionState.zone(school)).toInstant().minusSeconds(1));
        record(school, "TRIAL", "Trial %s by %d days, to %s".formatted(before == null ? "given" : "extended", days,
                DAY.format(newEnd)));
        return detail(id);
    }

    @Transactional
    public SchoolDetail changePlan(UUID id, String planCode) {
        School school = find(id);
        Plan plan = plans.findByCode(planCode).orElseThrow(() -> ResourceNotFoundException.of("Plan", planCode));
        String before = school.getPlan().getName();
        if (before.equals(plan.getName())) {
            return detail(id);
        }
        school.setPlan(plan);
        record(school, "PLAN", "Plan changed from %s to %s".formatted(before, plan.getName()));
        return detail(id);
    }

    @Transactional
    public SchoolDetail suspend(UUID id, String reason) {
        School school = find(id);
        if (school.getStatus() == SchoolStatus.SUSPENDED) {
            return detail(id);
        }
        school.setStatus(SchoolStatus.SUSPENDED);
        record(school, "SUSPENDED", "Suspended" + (reason == null || reason.isBlank() ? "" : ": " + reason.trim()));
        return detail(id);
    }

    /** Back to Active when it has paid before, otherwise to Trial; its dates decide the rest. */
    @Transactional
    public SchoolDetail reactivate(UUID id) {
        School school = find(id);
        if (school.getStatus() != SchoolStatus.SUSPENDED) {
            return detail(id);
        }
        school.setStatus(school.getPaidUntil() != null ? SchoolStatus.ACTIVE : SchoolStatus.TRIAL);
        record(school, "REACTIVATED", "Reactivated as " + (school.getStatus() == SchoolStatus.ACTIVE ? "Active" : "Trial"));
        return detail(id);
    }

    @Transactional
    public SchoolDetail notes(UUID id, String notes) {
        School school = find(id);
        String cleaned = notes == null || notes.isBlank() ? null : notes.strip();
        school.setPlatformNotes(cleaned);
        record(school, "NOTES", "Notes changed");
        return detail(id);
    }

    @Transactional
    public SchoolDetail markTest(UUID id, boolean test) {
        School school = find(id);
        if (school.isTest() != test) {
            school.setTest(test);
            record(school, "TEST", test ? "Marked as a test school" : "Marked as a real school");
        }
        return detail(id);
    }

    // =====================================================================

    /** A real school; the demo school is not the Super Admin's to see or change, so it is "not found". */
    School find(UUID id) {
        return schools.findByUuid(id).filter(s -> !s.isDemo())
                .orElseThrow(() -> ResourceNotFoundException.of("School", id));
    }

    void record(School school, String action, String detail) {
        events.save(new SubscriptionEvent(school.getId(), action, detail, signedInName()));
    }

    String signedInName() {
        Long id = currentUser.id();
        return id == null ? null : users.findById(id).map(user -> user.fullName()).orElse(null);
    }

    private static LocalDate trialEnd(School school) {
        return school.getTrialEndsAt() == null ? null
                : LocalDate.ofInstant(school.getTrialEndsAt(), SubscriptionState.zone(school));
    }

    private static LocalDate trialBase(LocalDate currentEnd) {
        LocalDate today = LocalDate.now(PLATFORM_ZONE);
        return currentEnd == null || currentEnd.isBefore(today) ? today : currentEnd;
    }

    /** The list's columns for some schools: admin email, last sign-in and active students. */
    List<SchoolRow> rows(List<School> found, LocalDate today, int grace) {
        if (found.isEmpty()) {
            return List.of();
        }
        Collection<Long> ids = found.stream().map(School::getId).toList();
        Map<Long, String> adminEmail = new HashMap<>();
        for (Object[] r : em.createQuery("select u.schoolId, u.email from User u join u.roles r"
                        + " where r.code = 'SCHOOL_ADMIN' and u.schoolId in :ids order by u.createdAt", Object[].class)
                .setParameter("ids", ids).getResultList()) {
            adminEmail.putIfAbsent((Long) r[0], (String) r[1]);
        }
        Map<Long, Instant> lastLogin = new HashMap<>();
        for (Object[] r : em.createQuery("select u.schoolId, max(u.lastLoginAt) from User u"
                        + " where u.schoolId in :ids group by u.schoolId", Object[].class)
                .setParameter("ids", ids).getResultList()) {
            lastLogin.put((Long) r[0], (Instant) r[1]);
        }
        List<SchoolRow> out = new ArrayList<>();
        for (School s : found) {
            SubscriptionState state = SubscriptionState.of(s, today, grace);
            out.add(new SchoolRow(s.getUuid(), s.getSchoolId(), s.getName(),
                    adminEmail.getOrDefault(s.getId(), s.getEmail()), s.getPlan().getCode(), s.getPlan().getName(),
                    state.phase(), trialEnd(s), s.getPaidUntil(), state.daysLeft(), activeStudents(s.getId()),
                    lastLogin.get(s.getId()), s.isTest()));
        }
        return out;
    }

    /** Counted inside the school's own boundary, so row-level security applies as for the school itself. */
    private long activeStudents(Long schoolId) {
        Long counted = TenantContext.runAs(schoolId, () ->
                tx.execute(status -> students.countByStatusAndDeletedAtIsNull(StudentStatus.ACTIVE)));
        return counted == null ? 0 : counted;
    }
}
