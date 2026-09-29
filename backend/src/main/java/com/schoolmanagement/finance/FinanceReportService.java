package com.schoolmanagement.finance;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.dto.CollectionSummary;
import com.schoolmanagement.finance.dto.DefaulterReport;
import com.schoolmanagement.finance.dto.DefaulterRow;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentSpecifications;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The reports a school actually runs: who owes money, and what came in.
 *
 * <p>Both are read-only aggregations over the ledger. Nothing here stores a
 * derived figure, so a report can never drift out of step with the invoices
 * and payments it describes.
 */
@Service
public class FinanceReportService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final StudentGuardianRepository guardianRepository;
    private final StudentRepository studentRepository;
    private final SchoolClock clock;

    public FinanceReportService(InvoiceRepository invoiceRepository,
                                PaymentRepository paymentRepository,
                                ExpenseRepository expenseRepository,
                                StudentGuardianRepository guardianRepository,
                                StudentRepository studentRepository,
                                SchoolClock clock) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.expenseRepository = expenseRepository;
        this.guardianRepository = guardianRepository;
        this.studentRepository = studentRepository;
        this.clock = clock;
    }

    /**
     * Defaulters, aged (FEE-14).
     *
     * <p>Ageing buckets are what make the list actionable. A parent thirty
     * days behind gets a reminder; one ninety days behind is a different
     * conversation entirely, and a flat "owes 40,000" cannot distinguish them.
     *
     * <p>Grouped per student rather than per invoice, because the school calls
     * a family once, not once per bill.
     */
    @Transactional(readOnly = true)
    public DefaulterReport defaulters(LocalDate asOf) {
        return defaulters(asOf, ClassScope.ALL);
    }

    /** As above, for one campus, class or section (current enrolment). */
    @Transactional(readOnly = true)
    public DefaulterReport defaulters(LocalDate asOf, ClassScope scope) {
        LocalDate cutoff = asOf == null ? clock.today() : asOf;
        List<Invoice> overdue = invoiceRepository.findOverdueAsOf(cutoff);

        if (scope.campusId() != null || scope.narrowsByEnrollment()) {
            // The same students the student list shows for this choice, so the
            // two screens never disagree about who is in Class 5 A.
            java.util.Set<Long> inScope = new java.util.HashSet<>(studentRepository.findAll(
                    StudentSpecifications.filter(null, null, null, scope)).stream()
                    .map(Student::getId).toList());
            overdue = overdue.stream().filter(i -> inScope.contains(i.getStudent().getId())).toList();
        }

        Map<Long, Bucket> byStudent = new LinkedHashMap<>();

        for (Invoice invoice : overdue) {
            Student student = invoice.getStudent();
            Bucket bucket = byStudent.computeIfAbsent(student.getId(), key -> new Bucket(student));

            long daysLate = ChronoUnit.DAYS.between(invoice.getDueDate(), cutoff);
            bucket.add(invoice.getBalanceAmount(), daysLate,
                    invoice.getSchoolClass() == null ? null : invoice.getSchoolClass().getName());
        }

        if (byStudent.isEmpty()) {
            return new DefaulterReport(cutoff, 0, "0.00", List.of());
        }

        // Guardian phones for the whole report in one query. The point of a
        // defaulters list is to ring people, so the number has to be on it --
        // but not at the cost of a query per row.
        Map<Long, String> phones = primaryGuardianPhones(byStudent.keySet().stream().toList());

        List<DefaulterRow> rows = byStudent.values().stream()
                .sorted(Comparator.comparing((Bucket b) -> b.total).reversed())
                .map(bucket -> bucket.toRow(phones.get(bucket.student.getId())))
                .toList();

        BigDecimal total = byStudent.values().stream()
                .map(bucket -> bucket.total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new DefaulterReport(cutoff, rows.size(), Money.format(total), rows);
    }

    /**
     * Income and expenditure over a range: the whole of the simple ledger.
     *
     * <p>{@code netPosition} is collected minus spent. It is deliberately NOT
     * called profit: that would require accruals, depreciation and a matching
     * principle this module does not model, and labelling a cash difference as
     * profit is how a school ends up making a decision on a number that means
     * something else.
     */
    @Transactional(readOnly = true)
    public CollectionSummary collections(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException("The start date must not be after the end date");
        }

        BigDecimal billed = invoiceRepository.sumBilledBetween(from, to);
        BigDecimal collected = paymentRepository.sumCollectedBetween(from, to);
        BigDecimal outstanding = invoiceRepository.sumOutstanding();
        BigDecimal spent = expenseRepository.sumBetween(from, to);

        Map<String, String> byMethod = new LinkedHashMap<>();
        for (Object[] row : paymentRepository.sumByMethodBetween(from, to)) {
            byMethod.put(((PaymentMethod) row[0]).name(),
                    Money.format((BigDecimal) row[1]));
        }

        List<CollectionSummary.CategoryTotal> byCategory = new ArrayList<>();
        for (Object[] row : expenseRepository.sumByCategoryBetween(from, to)) {
            byCategory.add(new CollectionSummary.CategoryTotal(
                    (String) row[0], Money.format((BigDecimal) row[1])));
        }

        return new CollectionSummary(
                from, to,
                Money.format(billed),
                Money.format(collected),
                Money.format(outstanding),
                Money.format(spent),
                Money.format(collected.subtract(spent)),
                byMethod, byCategory);
    }

    private Map<Long, String> primaryGuardianPhones(List<Long> studentIds) {
        Map<Long, String> phones = new HashMap<>();

        guardianRepository.findAllByStudentIdIn(studentIds).stream()
                .filter(link -> link.isPrimary())
                .forEach(link -> phones.put(
                        link.getStudent().getId(), link.getGuardian().getPhone()));

        return phones;
    }

    /** One student's overdue debt, split by how late each invoice is. */
    private static final class Bucket {

        private final Student student;
        private String className;
        private int invoices;
        private long oldestDays;
        private BigDecimal total = BigDecimal.ZERO;
        private BigDecimal current = BigDecimal.ZERO;
        private BigDecimal days31 = BigDecimal.ZERO;
        private BigDecimal days61 = BigDecimal.ZERO;
        private BigDecimal over90 = BigDecimal.ZERO;

        private Bucket(Student student) {
            this.student = student;
        }

        private void add(BigDecimal balance, long daysLate, String invoiceClassName) {
            invoices++;
            total = total.add(balance);
            oldestDays = Math.max(oldestDays, daysLate);

            if (className == null) {
                className = invoiceClassName;
            }

            if (daysLate <= 30) {
                current = current.add(balance);
            } else if (daysLate <= 60) {
                days31 = days31.add(balance);
            } else if (daysLate <= 90) {
                days61 = days61.add(balance);
            } else {
                over90 = over90.add(balance);
            }
        }

        private DefaulterRow toRow(String guardianPhone) {
            return new DefaulterRow(
                    student.getUuid(), student.fullName(), student.getAdmissionNumber(),
                    className, guardianPhone, invoices,
                    Money.format(total),
                    Money.format(current), Money.format(days31),
                    Money.format(days61), Money.format(over90),
                    (int) oldestDays);
        }
    }
}
