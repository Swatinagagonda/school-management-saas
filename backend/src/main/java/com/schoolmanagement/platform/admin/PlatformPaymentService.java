package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentPage;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentPreview;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentRow;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentTotals;
import com.schoolmanagement.platform.admin.PlatformDtos.RecordPayment;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolTotal;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolIds;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.subscription.SubscriptionEvent;
import com.schoolmanagement.platform.subscription.SubscriptionEventRepository;
import com.schoolmanagement.platform.subscription.SubscriptionPayment;
import com.schoolmanagement.platform.subscription.SubscriptionPaymentRepository;
import com.schoolmanagement.security.CurrentUser;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Super Admin, Payments (owner, 2026-11-07). The money reaches the owner by
 * UPI or bank transfer; the Super Admin records it here. Recording a payment
 * and activating the school are ONE step: the payment is saved, the school
 * moves to the plan paid for, its paid-until date moves on, and it becomes
 * Active -- together or not at all.
 */
@Service
public class PlatformPaymentService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @PersistenceContext
    private EntityManager em;

    private final SchoolRepository schools;
    private final PlanRepository plans;
    private final SubscriptionPaymentRepository payments;
    private final SubscriptionEventRepository events;
    private final CurrentUser currentUser;
    private final UserRepository users;

    public PlatformPaymentService(SchoolRepository schools, PlanRepository plans, SubscriptionPaymentRepository payments,
                                  SubscriptionEventRepository events, CurrentUser currentUser, UserRepository users) {
        this.schools = schools;
        this.plans = plans;
        this.payments = payments;
        this.events = events;
        this.currentUser = currentUser;
        this.users = users;
    }

    // =====================================================================
    // Record and activate
    // =====================================================================

    /** The new paid-until date before anything is saved, for the "check and confirm" step. */
    @Transactional(readOnly = true)
    public PaymentPreview preview(UUID schoolUuid, String planCode, int periodMonths) {
        School school = school(schoolUuid);
        Plan plan = planCode == null || planCode.isBlank() ? school.getPlan() : plan(planCode);
        LocalDate today = LocalDate.now(PlatformSchoolService.PLATFORM_ZONE);
        return new PaymentPreview(school.getUuid(), school.getSchoolId(), school.getName(), plan.getCode(),
                plan.getName(), school.getPaidUntil(), newPaidUntil(school.getPaidUntil(), today, periodMonths),
                money(plan.getPriceMinor() * periodMonths));
    }

    /**
     * Saves the payment and activates the school in one transaction. A
     * reference already recorded is refused, so the same money is never
     * entered twice.
     */
    @Transactional
    public PaymentRow record(RecordPayment request) {
        School school = school(request.schoolUuid());
        Plan plan = plan(request.planCode());
        LocalDate today = LocalDate.now(PlatformSchoolService.PLATFORM_ZONE);
        LocalDate paidOn = request.paidOn() == null ? today : request.paidOn();
        if (paidOn.isAfter(today)) {
            throw new BusinessRuleException("The payment date cannot be in the future.");
        }
        if (request.amount().signum() < 0 || request.amount().scale() > 2) {
            throw new BusinessRuleException("Enter the amount in rupees, with at most two decimals.");
        }
        String reference = request.reference().trim();
        Long same = em.createQuery("select count(p) from SubscriptionPayment p where lower(p.reference) = :r", Long.class)
                .setParameter("r", reference.toLowerCase(Locale.ROOT)).getSingleResult();
        if (same > 0) {
            throw new BusinessRuleException("A payment with reference " + reference + " is already recorded.");
        }
        long amountMinor = request.amount().movePointRight(2).longValueExact();
        LocalDate paidUntil = newPaidUntil(school.getPaidUntil(), today, request.periodMonths());
        String by = signedInName();

        SubscriptionPayment payment = payments.save(new SubscriptionPayment(school.getId(), plan.getId(),
                request.periodMonths(), amountMinor, request.method(), reference, paidOn, paidUntil, by));

        String planBefore = school.getPlan().getName();
        school.setPlan(plan);
        school.setPaidUntil(paidUntil);
        school.setStatus(SchoolStatus.ACTIVE);
        schools.save(school);

        events.save(new SubscriptionEvent(school.getId(), "PAYMENT",
                "₹%s received by %s (ref %s) for %d %s of %s%s; active, paid until %s".formatted(
                        money(amountMinor), request.method() == SubscriptionPayment.Method.UPI ? "UPI" : "bank transfer",
                        reference, request.periodMonths(), request.periodMonths() == 1 ? "month" : "months",
                        plan.getName(), planBefore.equals(plan.getName()) ? "" : " (was " + planBefore + ")",
                        DAY.format(paidUntil)), by));
        return row(payment, school, plan);
    }

    /** The next period starts the day after the current one ends, or today when it has ended. */
    static LocalDate newPaidUntil(LocalDate current, LocalDate today, int months) {
        LocalDate start = current != null && !current.isBefore(today) ? current.plusDays(1) : today;
        return start.plusMonths(months).minusDays(1);
    }

    // =====================================================================
    // The Payments page
    // =====================================================================

    /**
     * @param school a school ID (SCH007) or part of a school's name; null for all
     */
    @Transactional(readOnly = true)
    public PaymentPage list(String school, LocalDate from, LocalDate to, int page, int size) {
        int safeSize = Math.clamp(size, 1, 200);
        int safePage = Math.max(0, page);
        List<PaymentRow> rows = query(school, from, to, safePage * safeSize, safeSize);
        long total = count(school, from, to);
        return new PaymentPage(totals(), rows, total, safePage, safeSize);
    }

    /** Every payment matching the filters, for the CSV download. */
    @Transactional(readOnly = true)
    public List<PaymentRow> all(String school, LocalDate from, LocalDate to) {
        return query(school, from, to, 0, 100_000);
    }

    @Transactional(readOnly = true)
    public PaymentTotals totals() {
        LocalDate today = LocalDate.now(PlatformSchoolService.PLATFORM_ZONE);
        return new PaymentTotals(money(sum(null)), money(sum(today.withDayOfMonth(1))),
                money(sum(today.withDayOfYear(1))), payments.count());
    }

    /** Each school's total paid, highest first. */
    @Transactional(readOnly = true)
    public List<SchoolTotal> bySchool(String school, LocalDate from, LocalDate to) {
        Filter f = filter(school, from, to);
        TypedQuery<Object[]> q = em.createQuery("select s, sum(p.amountMinor), count(p), max(p.paidOn)"
                + " from SubscriptionPayment p, School s where s.id = p.schoolId" + f.where
                + " group by s order by sum(p.amountMinor) desc", Object[].class);
        f.params.forEach(q::setParameter);
        List<SchoolTotal> out = new ArrayList<>();
        for (Object[] r : q.getResultList()) {
            School s = (School) r[0];
            out.add(new SchoolTotal(s.getUuid(), s.getSchoolId(), s.getName(), money((Long) r[1]), (Long) r[2],
                    (LocalDate) r[3], s.getPaidUntil()));
        }
        return out;
    }

    /** One school's payments, newest first, for its page. */
    @Transactional(readOnly = true)
    public List<PaymentRow> forSchool(School school) {
        Map<Long, Plan> planById = new HashMap<>();
        return payments.findBySchoolIdOrderByPaidOnDescIdDesc(school.getId()).stream()
                .map(p -> row(p, school, planById.computeIfAbsent(p.getPlanId(), id -> plans.findById(id).orElse(null))))
                .toList();
    }

    /** RFC 4180 with a byte order mark, and no cell read as a formula. */
    public static String csv(List<PaymentRow> rows) {
        StringBuilder out = new StringBuilder("﻿");
        line(out, List.of("Date", "School ID", "School", "Plan", "Months", "Amount", "Currency", "Method", "Reference",
                "Paid until", "Recorded by"));
        for (PaymentRow r : rows) {
            line(out, List.of(r.paidOn().toString(), r.schoolId(), r.schoolName(), nz(r.planName()),
                    String.valueOf(r.periodMonths()), r.amount(), r.currency(), r.method().name(), r.reference(),
                    r.paidUntil().toString(), nz(r.recordedBy())));
        }
        return out.toString();
    }

    // =====================================================================

    private record Filter(String where, Map<String, Object> params) {
    }

    private static Filter filter(String school, LocalDate from, LocalDate to) {
        // A demo school has no payments (a trigger refuses them, V58); left out here too.
        StringBuilder where = new StringBuilder(" and s.demo = false");
        Map<String, Object> params = new HashMap<>();
        String q = school == null ? "" : school.trim();
        if (!q.isEmpty()) {
            Optional<Long> number = SchoolIds.parse(q);
            if (number.isPresent()) {
                where.append(" and s.schoolNumber = :number");
                params.put("number", number.get());
            } else {
                where.append(" and lower(s.name) like :q");
                params.put("q", "%" + q.toLowerCase(Locale.ROOT) + "%");
            }
        }
        if (from != null) {
            where.append(" and p.paidOn >= :from");
            params.put("from", from);
        }
        if (to != null) {
            where.append(" and p.paidOn <= :to");
            params.put("to", to);
        }
        return new Filter(where.toString(), params);
    }

    private List<PaymentRow> query(String school, LocalDate from, LocalDate to, int first, int max) {
        Filter f = filter(school, from, to);
        TypedQuery<Object[]> q = em.createQuery("select p, s, pl from SubscriptionPayment p, School s, Plan pl"
                + " where s.id = p.schoolId and pl.id = p.planId" + f.where
                + " order by p.paidOn desc, p.id desc", Object[].class);
        f.params.forEach(q::setParameter);
        return q.setFirstResult(first).setMaxResults(max).getResultList().stream()
                .map(r -> row((SubscriptionPayment) r[0], (School) r[1], (Plan) r[2]))
                .toList();
    }

    private long count(String school, LocalDate from, LocalDate to) {
        Filter f = filter(school, from, to);
        TypedQuery<Long> q = em.createQuery("select count(p) from SubscriptionPayment p, School s"
                + " where s.id = p.schoolId" + f.where, Long.class);
        f.params.forEach(q::setParameter);
        return q.getSingleResult();
    }

    private long sum(LocalDate since) {
        TypedQuery<Long> q = em.createQuery("select coalesce(sum(p.amountMinor), 0) from SubscriptionPayment p"
                + (since == null ? "" : " where p.paidOn >= :since"), Long.class);
        if (since != null) {
            q.setParameter("since", since);
        }
        return q.getSingleResult();
    }

    private static PaymentRow row(SubscriptionPayment p, School s, Plan plan) {
        return new PaymentRow(p.getUuid(), p.getPaidOn(), s.getUuid(), s.getSchoolId(), s.getName(),
                plan == null ? null : plan.getName(), p.getPeriodMonths(), money(p.getAmountMinor()), p.getCurrency(),
                p.getMethod(), p.getReference(), p.getPaidUntil(), p.getRecordedBy());
    }

    static String money(long minor) {
        return BigDecimal.valueOf(minor, 2).setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }

    /** A real school: a demo school takes no payments, so it is "not found" here. */
    private School school(UUID id) {
        return schools.findByUuid(id).filter(s -> !s.isDemo()).orElseThrow(() -> ResourceNotFoundException.of("School", id));
    }

    private Plan plan(String code) {
        return plans.findByCode(code).orElseThrow(() -> ResourceNotFoundException.of("Plan", code));
    }

    private String signedInName() {
        Long id = currentUser.id();
        return id == null ? null : users.findById(id).map(user -> user.fullName()).orElse(null);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static void line(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(cell(cells.get(i)));
        }
        out.append("\r\n");
    }

    static String cell(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
