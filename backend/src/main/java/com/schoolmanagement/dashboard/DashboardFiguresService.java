package com.schoolmanagement.dashboard;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.dashboard.dto.ClassBoard;
import com.schoolmanagement.dashboard.dto.ClassFees;
import com.schoolmanagement.dashboard.dto.MoneyFigures;
import com.schoolmanagement.dashboard.dto.PeopleFigures;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The figures behind the dashboard's cards, charts and class-wise table.
 *
 * <p>Each method is its own endpoint with its own permission, so a teacher's
 * dashboard never fetches money and an accountant's never fetches registers.
 * Every figure is a grouped query over the caller's school (Hibernate's tenant
 * filter and the database's row policy both apply); nothing is stored, so the
 * dashboard cannot drift from the ledger and the registers.
 *
 * <p>"Today" is the school's today, in its timezone: in India the server's UTC
 * date is yesterday until 5:30 in the morning.
 */
@Service
public class DashboardFiguresService {

    /** Months on the charts, this one included. */
    static final int CHART_MONTHS = 12;

    private final PaymentRepository payments;
    private final ExpenseRepository expenses;
    private final InvoiceRepository invoices;
    private final StudentRepository students;
    private final StaffRepository staff;
    private final StudentGuardianRepository guardianLinks;
    private final SectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final AttendanceRecordRepository attendance;
    private final AcademicSessionRepository sessions;
    private final SchoolClock clock;

    public DashboardFiguresService(PaymentRepository payments, ExpenseRepository expenses,
                                   InvoiceRepository invoices, StudentRepository students,
                                   StaffRepository staff, StudentGuardianRepository guardianLinks,
                                   SectionRepository sections, EnrollmentRepository enrollments,
                                   AttendanceRecordRepository attendance,
                                   AcademicSessionRepository sessions, SchoolClock clock) {
        this.payments = payments;
        this.expenses = expenses;
        this.invoices = invoices;
        this.students = students;
        this.staff = staff;
        this.guardianLinks = guardianLinks;
        this.sections = sections;
        this.enrollments = enrollments;
        this.attendance = attendance;
        this.sessions = sessions;
        this.clock = clock;
    }

    // =====================================================================
    // Money
    // =====================================================================

    /**
     * Self collection (Admin access, 2026-12-01): only the fees this person collected, today, this month and this
     * financial year. Reversals of their receipts subtract. Nothing about the school's totals or expenses.
     */
    @Transactional(readOnly = true)
    public com.schoolmanagement.dashboard.dto.MyCollection myCollection(Long userId) {
        LocalDate today = clock.today();
        LocalDate yearStart = financialYearStart(today);
        return new com.schoolmanagement.dashboard.dto.MyCollection(today, yearStart, new MoneyFigures.Period(
                Money.format(payments.sumCollectedByBetween(userId, today, today)),
                Money.format(payments.sumCollectedByBetween(userId, today.withDayOfMonth(1), today)),
                Money.format(payments.sumCollectedByBetween(userId, yearStart, today))));
    }

    @Transactional(readOnly = true)
    public MoneyFigures money() {
        LocalDate today = clock.today();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate yearStart = financialYearStart(today);

        BigDecimal incomeMonth = payments.sumCollectedBetween(monthStart, today);
        BigDecimal spentMonth = expenses.sumBetween(monthStart, today);

        MoneyFigures.Period income = new MoneyFigures.Period(
                Money.format(payments.sumCollectedBetween(today, today)),
                Money.format(incomeMonth),
                Money.format(payments.sumCollectedBetween(yearStart, today)));
        MoneyFigures.Period spent = new MoneyFigures.Period(
                Money.format(expenses.sumBetween(today, today)),
                Money.format(spentMonth),
                Money.format(expenses.sumBetween(yearStart, today)));

        return new MoneyFigures(today, yearStart, income, spent,
                Money.format(incomeMonth.subtract(spentMonth)),
                invoices.countOutstanding(), Money.format(invoices.sumOutstanding()),
                months(YearMonth.from(today)));
    }

    /** The Indian financial year, 1 April to 31 March, that {@code day} falls in. */
    static LocalDate financialYearStart(LocalDate day) {
        int year = day.getMonthValue() >= Month.APRIL.getValue() ? day.getYear() : day.getYear() - 1;
        return LocalDate.of(year, Month.APRIL, 1);
    }

    /** The last {@link #CHART_MONTHS} months, three grouped queries in all. */
    private List<MoneyFigures.Month> months(YearMonth current) {
        YearMonth first = current.minusMonths(CHART_MONTHS - 1);
        LocalDate from = first.atDay(1);
        LocalDate to = current.atEndOfMonth();

        Map<YearMonth, BigDecimal> income = byMonth(payments.sumCollectedByMonth(from, to));
        Map<YearMonth, BigDecimal> spent = byMonth(expenses.sumByMonth(from, to));

        List<String> periods = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(current); m = m.plusMonths(1)) {
            periods.add(m.toString());
        }
        Map<String, BigDecimal[]> billed = new HashMap<>();
        for (Object[] row : invoices.billedByPeriod(periods)) {
            billed.put((String) row[0], new BigDecimal[] {(BigDecimal) row[1], (BigDecimal) row[2]});
        }

        List<MoneyFigures.Month> months = new ArrayList<>();
        for (String period : periods) {
            YearMonth m = YearMonth.parse(period);
            BigDecimal[] fees = billed.getOrDefault(period, new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            months.add(new MoneyFigures.Month(period,
                    Money.format(income.getOrDefault(m, BigDecimal.ZERO)),
                    Money.format(spent.getOrDefault(m, BigDecimal.ZERO)),
                    Money.format(fees[0]), Money.format(fees[0].subtract(fees[1])), Money.format(fees[1])));
        }
        return months;
    }

    private static Map<YearMonth, BigDecimal> byMonth(List<Object[]> rows) {
        Map<YearMonth, BigDecimal> totals = new HashMap<>();
        for (Object[] row : rows) {
            totals.put(YearMonth.of(((Number) row[0]).intValue(), ((Number) row[1]).intValue()),
                    (BigDecimal) row[2]);
        }
        return totals;
    }

    // =====================================================================
    // People
    // =====================================================================

    @Transactional(readOnly = true)
    public PeopleFigures.Students students() {
        Map<Gender, Long> byGender = byGender(students.countActiveByGender());
        Object[] parents = guardianLinks.countParentsOfActiveStudents().getFirst();
        return new PeopleFigures.Students(total(byGender),
                byGender.get(Gender.MALE), byGender.get(Gender.FEMALE), byGender.get(Gender.OTHER),
                ((Number) parents[0]).longValue(), ((Number) parents[1]).longValue());
    }

    @Transactional(readOnly = true)
    public PeopleFigures.Staff staff() {
        Map<Gender, Long> byGender = byGender(staff.countActiveByGender());
        return new PeopleFigures.Staff(total(byGender),
                byGender.get(Gender.MALE), byGender.get(Gender.FEMALE), byGender.get(Gender.OTHER));
    }

    private static Map<Gender, Long> byGender(List<Object[]> rows) {
        Map<Gender, Long> counts = new EnumMap<>(Gender.class);
        for (Gender gender : Gender.values()) {
            counts.put(gender, 0L);
        }
        for (Object[] row : rows) {
            counts.put((Gender) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private static long total(Map<Gender, Long> counts) {
        return counts.values().stream().mapToLong(Long::longValue).sum();
    }

    // =====================================================================
    // Class-wise table
    // =====================================================================

    /** Every section's register for a day: today when {@code date} is null. */
    @Transactional(readOnly = true)
    public ClassBoard classes(LocalDate date) {
        LocalDate day = date == null ? clock.today() : date;
        if (day.isAfter(clock.today())) {
            throw new BusinessRuleException("The date must not be in the future");
        }
        AcademicSession session = sessions.findByCurrentTrue().orElse(null);
        if (session == null) {
            return new ClassBoard(day, List.of(), new ClassBoard.Totals(0, 0, 0, 0, 0));
        }

        Map<Long, Long> strength = counts(enrollments.countOccupiedSeatsBySection(session.getId()));
        Map<Long, Map<AttendanceStatus, Long>> marks = new HashMap<>();
        for (Object[] row : attendance.countBySectionAndStatusOn(day)) {
            marks.computeIfAbsent((Long) row[0], key -> new EnumMap<>(AttendanceStatus.class))
                    .put((AttendanceStatus) row[1], ((Number) row[2]).longValue());
        }

        List<ClassBoard.Row> rows = new ArrayList<>();
        long[] totals = new long[5];
        for (Section section : sections.findAllActive()) {
            Map<AttendanceStatus, Long> m = marks.getOrDefault(section.getId(), Map.of());
            long enrolled = strength.getOrDefault(section.getId(), 0L);
            long present = m.getOrDefault(AttendanceStatus.PRESENT, 0L)
                    + m.getOrDefault(AttendanceStatus.LATE, 0L)
                    + m.getOrDefault(AttendanceStatus.HALF_DAY, 0L);
            long absent = m.getOrDefault(AttendanceStatus.ABSENT, 0L);
            long leave = m.getOrDefault(AttendanceStatus.EXCUSED, 0L);
            // Marks for students who have since left the section can make the
            // marked count exceed the roll; "not marked" never goes negative.
            long notMarked = Math.max(enrolled - present - absent - leave, 0);

            rows.add(new ClassBoard.Row(section.getUuid(), section.getSchoolClass().getName(),
                    section.getName(), enrolled, present, absent, leave, notMarked));
            long[] add = {enrolled, present, absent, leave, notMarked};
            for (int i = 0; i < totals.length; i++) {
                totals[i] += add[i];
            }
        }
        return new ClassBoard(day, rows,
                new ClassBoard.Totals(totals[0], totals[1], totals[2], totals[3], totals[4]));
    }

    /** One billing month's fees per section: this month when {@code month} is null. */
    @Transactional(readOnly = true)
    public ClassFees classFees(String month) {
        YearMonth period = month == null ? YearMonth.from(clock.today()) : parseMonth(month);
        AcademicSession session = sessions.findByCurrentTrue().orElse(null);

        Map<Long, BigDecimal[]> fees = new HashMap<>();
        if (session != null) {
            for (Object[] row : invoices.billedBySection(session.getId(), period.toString())) {
                fees.put((Long) row[0], new BigDecimal[] {(BigDecimal) row[1], (BigDecimal) row[2]});
            }
        }

        List<ClassFees.Row> rows = new ArrayList<>();
        BigDecimal billed = BigDecimal.ZERO;
        BigDecimal balance = BigDecimal.ZERO;
        for (Section section : session == null ? List.<Section>of() : sections.findAllActive()) {
            BigDecimal[] f = fees.getOrDefault(section.getId(), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            rows.add(row(section, f[0], f[1]));
            billed = billed.add(f[0]);
            balance = balance.add(f[1]);
        }
        return new ClassFees(period.toString(), rows,
                new ClassFees.Row(null, null, null, Money.format(billed),
                        Money.format(billed.subtract(balance)), Money.format(balance)));
    }

    private static ClassFees.Row row(Section section, BigDecimal billed, BigDecimal balance) {
        return new ClassFees.Row(section.getUuid(), section.getSchoolClass().getName(), section.getName(),
                Money.format(billed), Money.format(billed.subtract(balance)), Money.format(balance));
    }

    private static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (Exception exception) {
            throw new BusinessRuleException("Month must look like 2026-09");
        }
    }

    private static Map<Long, Long> counts(List<Object[]> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }
}
