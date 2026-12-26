package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentAllocationRequest;
import com.schoolmanagement.finance.dto.DefaulterRow;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.ReversePaymentRequest;
import com.schoolmanagement.finance.dto.VoidInvoiceRequest;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The fee module: configuration, billing, collection and reversal.
 *
 * <p>This suite is deliberately the largest in the project. A fee bug is not a
 * defect, it is a lost customer -- a parent billed twice, or a receipt that
 * does not reconcile, destroys trust in a way a broken report never does.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario runs in its own transaction with the tenant
 * already set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Fees")
class FeeServiceTest {

    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private com.schoolmanagement.platform.school.SchoolClock clock;
    @Autowired private PaymentService payments;
    @Autowired private PayAheadService payAhead;
    @Autowired private ExpenseService expenses;
    @Autowired private FinanceReportService reports;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private jakarta.persistence.EntityManager entityManager;
    @Autowired private com.schoolmanagement.iam.user.UserRepository userRepository;
    @Autowired private com.schoolmanagement.iam.role.RoleRepository roleRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse section;
    private FeeHeadResponse tuition;

    /** The session starts in April, so month index 0 is April. */
    private static final LocalDate SESSION_START = LocalDate.of(2026, 4, 1);
    private static final String APRIL = "2026-04";
    private static final String MAY = "2026-05";
    private static final String JUNE = "2026-06";
    private static final LocalDate ISSUE = LocalDate.of(2026, 4, 1);

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Fee " + u, "FE" + u, "fe" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", SESSION_START, LocalDate.of(2027, 3, 31), true)));

        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        tuition = head("Tuition", "TUITION", new BigDecimal("5000.00"));
    }

    @AfterEach
    void clearTenant() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    /** Signs in as a real accountant, so the payment records who took it. */
    private void signInAsAccountant(String first, String last) {
        Long userId = as(() -> {
            var role = roleRepository.findSystemRoleByCode("ACCOUNTANT").orElseThrow();
            var user = new com.schoolmanagement.iam.user.User(schoolId,
                    "cashier+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), first, last);
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        var loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        var principal = com.schoolmanagement.security.UserPrincipal.from(loaded);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    // ---------------------------------------------------------------- fixtures

    private FeeHeadResponse head(String name, String code, BigDecimal amount) {
        return as(() -> setup.createHead(
                new FeeHeadRequest(name, code, FeeHeadType.RECURRING, amount, false, 0)));
    }

    private void structure(BigDecimal monthlyAmount) {
        structure(monthlyAmount, FeeFrequency.MONTHLY);
    }

    private void structure(BigDecimal amount, FeeFrequency frequency) {
        as(() -> setup.createStructure(new FeeStructureRequest(
                "Grade 5 fees", grade.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), amount, frequency, 10)))));
    }

    private StudentDetail enrolledStudent(String first) {
        return enrolledStudent(first, LocalDate.of(2024, 4, 1));
    }

    private StudentDetail enrolledStudent(String first, LocalDate admittedOn) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                admittedOn, null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));

        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private GenerateInvoicesResponse generate(String period) {
        return as(() -> invoices.generate(
                new GenerateInvoicesRequest(period, ISSUE, null, null)));
    }

    private InvoiceSummary onlyInvoiceFor(StudentDetail student) {
        List<InvoiceSummary> list = as(() -> invoices.forStudent(student.id()));
        assertThat(list).hasSize(1);
        return list.getFirst();
    }

    // =====================================================================

    @Nested
    @DisplayName("Configuration")
    class Configuration {

        @Test
        @DisplayName("fee head codes are normalised and unique")
        void headCodes() {
            assertThat(head("Transport", "transport", new BigDecimal("1500.00")).code())
                    .isEqualTo("TRANSPORT");

            assertThatThrownBy(() -> head("Other", "TRANSPORT", BigDecimal.TEN))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        @DisplayName("a class cannot have two structures for the same session and scope")
        void oneStructurePerClass() {
            structure(new BigDecimal("5000.00"));

            assertThatThrownBy(() -> structure(new BigDecimal("6000.00")))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already has a fee structure");
        }

        @Test
        @DisplayName("the same fee head twice in one structure is rejected")
        void rejectsDuplicateHeadInStructure() {
            assertThatThrownBy(() -> as(() -> setup.createStructure(new FeeStructureRequest(
                    "Grade 5", grade.id(), null,
                    List.of(new FeeStructureItemRequest(tuition.id(), BigDecimal.TEN,
                                    FeeFrequency.MONTHLY, 10),
                            new FeeStructureItemRequest(tuition.id(), BigDecimal.ONE,
                                    FeeFrequency.MONTHLY, 10))))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("twice");
        }

        @Test
        @DisplayName("a percentage concession above 100 is rejected")
        void rejectsAbsurdPercentage() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThatThrownBy(() -> as(() -> setup.grantConcession(new ConcessionRequest(
                    ayesha.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("150"),
                    "Too generous", SESSION_START, null, null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("100");
        }

        @Test
        @DisplayName("a concession records who approved it and why")
        void concessionIsAuditable() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            var granted = as(() -> setup.grantConcession(new ConcessionRequest(
                    ayesha.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("50"),
                    "Staff child", SESSION_START, null, null)));

            // An unexplained discount is how fee fraud happens.
            assertThat(granted.reason()).isEqualTo("Staff child");
            assertThat(as(() -> setup.listConcessionsFor(ayesha.id()))).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Generation (FEE-4, FEE-5)")
    class Generation {

        @Test
        @DisplayName("bills every enrolled student once")
        void generatesInvoices() {
            structure(new BigDecimal("5000.00"));
            enrolledStudent("Ayesha");
            enrolledStudent("Bilal");

            GenerateInvoicesResponse result = generate(APRIL);

            assertThat(result.generated()).isEqualTo(2);
            assertThat(result.skippedAlreadyInvoiced()).isZero();
            assertThat(result.totalBilled()).isEqualTo("10000.00");
        }

        @Test
        @DisplayName("FEE-5: re-running the same period bills nobody twice")
        void generationIsIdempotent() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            GenerateInvoicesResponse first = generate(APRIL);
            GenerateInvoicesResponse second = generate(APRIL);

            assertThat(first.generated()).isEqualTo(1);
            assertThat(second.generated()).isZero();
            assertThat(second.skippedAlreadyInvoiced()).isEqualTo(1);

            // The decisive check: one invoice, not two.
            assertThat(as(() -> invoices.forStudent(ayesha.id()))).hasSize(1);
        }

        @Test
        @DisplayName("running five times still leaves one invoice per student")
        void repeatedRunsDoNotAccumulate() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            for (int i = 0; i < 5; i++) {
                generate(APRIL);
            }

            assertThat(as(() -> invoices.forStudent(ayesha.id()))).hasSize(1);
        }

        @Test
        @DisplayName("a different period produces a separate invoice")
        void differentPeriodsAreSeparate() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            generate(APRIL);
            generate(MAY);

            assertThat(as(() -> invoices.forStudent(ayesha.id())))
                    .extracting(InvoiceSummary::billingPeriod)
                    .containsExactlyInAnyOrder(APRIL, MAY);
        }

        @Test
        @DisplayName("a student with no fee structure is reported, not billed")
        void reportsMissingStructure() {
            enrolledStudent("Ayesha");

            GenerateInvoicesResponse result = generate(APRIL);

            assertThat(result.generated()).isZero();
            assertThat(result.skippedNoStructure()).isEqualTo(1);
            assertThat(result.warnings()).first().asString().contains("no active fee structure");
        }

        @Test
        @DisplayName("a quarterly item bills in the first month of the quarter only")
        void quarterlyBillsOnSchedule() {
            structure(new BigDecimal("9000.00"), FeeFrequency.QUARTERLY);
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // April is month 0 of the session, so the quarter falls due.
            assertThat(generate(APRIL).generated()).isEqualTo(1);
            // May is month 1: nothing due, and that is not an error.
            assertThat(generate(MAY).generated()).isZero();

            assertThat(as(() -> invoices.forStudent(ayesha.id()))).hasSize(1);
        }

        @Test
        @DisplayName("a student who joined after a month is not billed for it, and the run says so")
        void lateJoinerNotBilledForEarlierMonth() {
            structure(new BigDecimal("5000.00"));
            enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal", LocalDate.of(2026, 5, 15));

            GenerateInvoicesResponse april = generate(APRIL);
            assertThat(april.generated()).isEqualTo(1);
            assertThat(april.warnings()).first().asString()
                    .isEqualTo("1 student joined after April, so was not billed for it.");
            assertThat(as(() -> invoices.forStudent(bilal.id()))).isEmpty();

            // May is the month Bilal joined, so May bills him.
            assertThat(generate(MAY).generated()).isEqualTo(2);
            assertThat(onlyInvoiceFor(bilal).billingPeriod()).isEqualTo(MAY);
        }

        @Test
        @DisplayName("the fee bill check leaves out a month before anyone had joined")
        void billingCheckIgnoresMonthBeforeAnyoneJoined() {
            java.time.YearMonth thisMonth = java.time.YearMonth.from(as(() -> clock.today()));
            java.time.YearMonth lastMonth = thisMonth.minusMonths(1);
            org.junit.jupiter.api.Assumptions.assumeTrue(
                    !lastMonth.isBefore(java.time.YearMonth.from(SESSION_START))
                            && !thisMonth.isAfter(java.time.YearMonth.of(2027, 3)),
                    "today is outside the test's school year");
            structure(new BigDecimal("5000.00"));
            enrolledStudent("Ayesha", thisMonth.atDay(1));

            assertThat(as(() -> invoices.billingCheck())).containsExactly(
                    new com.schoolmanagement.finance.dto.BillingMonth(lastMonth.toString(), false, false),
                    new com.schoolmanagement.finance.dto.BillingMonth(thisMonth.toString(), true, false));
        }

        @Test
        @DisplayName("the fee bill check: fees due by the fee setup's frequency, and whether bills exist")
        void billingCheck() {
            // "Today" is the school's own day, so it is asked inside the school (2026-11-13).
            java.time.YearMonth thisMonth = java.time.YearMonth.from(as(() -> clock.today()));
            java.time.YearMonth lastMonth = thisMonth.minusMonths(1);
            // The check looks at last month and this month inside the school year, so it needs both inside it.
            org.junit.jupiter.api.Assumptions.assumeTrue(
                    !lastMonth.isBefore(java.time.YearMonth.from(SESSION_START))
                            && !thisMonth.isAfter(java.time.YearMonth.of(2027, 3)),
                    "today is outside the test's school year");
            structure(new BigDecimal("9000.00"), FeeFrequency.QUARTERLY);
            enrolledStudent("Ayesha");
            generate(lastMonth.toString());

            long index = java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.from(SESSION_START), thisMonth);
            assertThat(as(() -> invoices.billingCheck())).containsExactly(
                    new com.schoolmanagement.finance.dto.BillingMonth(lastMonth.toString(), (index - 1) % 3 == 0, (index - 1) % 3 == 0),
                    new com.schoolmanagement.finance.dto.BillingMonth(thisMonth.toString(), index % 3 == 0, false));
        }

        @Test
        @DisplayName("a student with fee bills cannot be archived; they are marked as left instead")
        void billedStudentIsNotArchived() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            assertThatThrownBy(() -> as(() -> {
                students.delete(ayesha.id());
                return null;
            }))
                    .isInstanceOf(com.schoolmanagement.common.error.BusinessRuleException.class)
                    .hasMessageContaining("Mark them as Withdrawn, Transferred or Passed out instead");
        }

        @Test
        @DisplayName("an invoice adds up: gross minus discount equals net")
        void invoiceArithmetic() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            as(() -> setup.grantConcession(new ConcessionRequest(
                    ayesha.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("20"),
                    "Sibling discount", SESSION_START, null, null)));

            generate(APRIL);
            InvoiceResponse invoice = as(() -> invoices.get(onlyInvoiceFor(ayesha).id()));

            assertThat(invoice.grossAmount()).isEqualTo("5000.00");
            assertThat(invoice.discountAmount()).isEqualTo("1000.00");
            assertThat(invoice.netAmount()).isEqualTo("4000.00");
            assertThat(invoice.balanceAmount()).isEqualTo("4000.00");
        }

        @Test
        @DisplayName("a fixed concession larger than the charge cannot make the bill negative")
        void concessionCannotGoNegative() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            as(() -> setup.grantConcession(new ConcessionRequest(
                    // On the fee item: since 2026-12-07 a fixed amount names one (owner's choice (a)).
                    ayesha.id(), tuition.id(), ConcessionType.FIXED, new BigDecimal("9999.00"),
                    "Full scholarship", SESSION_START, null, null)));

            generate(APRIL);
            InvoiceResponse invoice = as(() -> invoices.get(onlyInvoiceFor(ayesha).id()));

            // Clamped to the line amount. A negative invoice would be rejected
            // by the CHECK constraint and fail the whole run.
            assertThat(invoice.discountAmount()).isEqualTo("5000.00");
            assertThat(invoice.netAmount()).isEqualTo("0.00");
            // Nothing to collect, so it is settled rather than outstanding.
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
        }

        @Test
        @DisplayName("a concession outside its validity window does not apply")
        void expiredConcessionIsIgnored() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");

            as(() -> setup.grantConcession(new ConcessionRequest(
                    ayesha.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("50"),
                    "Expired bursary", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), null)));

            generate(APRIL);

            assertThat(as(() -> invoices.get(onlyInvoiceFor(ayesha).id())).discountAmount())
                    .isEqualTo("0.00");
        }

        @Test
        @DisplayName("invoice numbers are unique and sequential")
        void invoiceNumbering() {
            structure(new BigDecimal("5000.00"));
            enrolledStudent("Ayesha");
            enrolledStudent("Bilal");

            generate(APRIL);

            List<String> numbers = as(() -> invoices.list(PageRequest.of(0, 20))).content()
                    .stream().map(InvoiceSummary::invoiceNumber).toList();

            assertThat(numbers).hasSize(2).doesNotHaveDuplicates();
            assertThat(numbers).allSatisfy(n -> assertThat(n).startsWith("INV-"));
        }
    }

    @Nested
    @DisplayName("Filters: campus, class, section (STEP 2A)")
    class Filters {

        private StudentDetail inA;
        private StudentDetail inB;
        private SectionResponse sectionB;

        @BeforeEach
        void twoSections() {
            structure(new BigDecimal("5000.00"));
            sectionB = as(() -> academics.createSection(grade.id(), new SectionRequest("B", 40, null)));
            inA = enrolledStudent("Anu");
            inB = as(() -> students.admit(new StudentRequest(
                    "Bala", "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                    LocalDate.of(2024, 4, 1), null, null, null, null, null,
                    null, null, null, null, List.of(), null, null)));
            as(() -> enrollments.enrol(new EnrollmentRequest(inB.id(), sectionB.id(), null, null)));
            generate(APRIL);
        }

        private com.schoolmanagement.people.enrollment.ClassScope section(SectionResponse s) {
            return new com.schoolmanagement.people.enrollment.ClassScope(null, null, s.id());
        }

        @Test
        @DisplayName("invoices narrow to one section, and the whole class keeps both")
        void invoicesBySection() {
            var onlyB = as(() -> invoices.list(section(sectionB), null, PageRequest.of(0, 20))).content();
            assertThat(onlyB).extracting(InvoiceSummary::studentId).containsExactly(inB.id());

            var wholeClass = as(() -> invoices.list(
                    new com.schoolmanagement.people.enrollment.ClassScope(null, grade.id(), null),
                    null, PageRequest.of(0, 20))).content();
            assertThat(wholeClass).hasSize(2);

            assertThat(as(() -> invoices.list(com.schoolmanagement.people.enrollment.ClassScope.ALL,
                    InvoiceStatus.PAID, PageRequest.of(0, 20))).content()).isEmpty();
        }

        @Test
        @DisplayName("receipts narrow by section and by date")
        void receiptsBySectionAndDate() {
            as(() -> payments.record(new RecordPaymentRequest(
                    inA.id(), new BigDecimal("100.00"), PaymentMethod.CASH, null, null, null, List.of())));
            as(() -> payments.record(new RecordPaymentRequest(
                    inB.id(), new BigDecimal("200.00"), PaymentMethod.CASH, null, null, null, List.of())));

            var onlyA = as(() -> payments.list(section(section), null, null, PageRequest.of(0, 20))).content();
            assertThat(onlyA).extracting(PaymentResponse::amount).containsExactly("100.00");

            LocalDate today = LocalDate.now();
            assertThat(as(() -> payments.list(com.schoolmanagement.people.enrollment.ClassScope.ALL,
                    today, today, PageRequest.of(0, 20))).content()).hasSize(2);
            assertThat(as(() -> payments.list(com.schoolmanagement.people.enrollment.ClassScope.ALL,
                    today.plusDays(1), null, PageRequest.of(0, 20))).content()).isEmpty();
            assertThatThrownBy(() -> as(() -> payments.list(com.schoolmanagement.people.enrollment.ClassScope.ALL,
                    today, today.minusDays(1), PageRequest.of(0, 20))))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("defaulters and the student list agree on who is in a section")
        void defaultersAndStudentsAgree() {
            var defaulters = as(() -> reports.defaulters(LocalDate.of(2026, 8, 1), section(sectionB)));
            assertThat(defaulters.rows()).extracting(DefaulterRow::studentId).containsExactly(inB.id());

            var studentsInB = as(() -> students.searchIn(null, null, null, section(sectionB),
                    PageRequest.of(0, 20))).content();
            assertThat(studentsInB).extracting(s -> s.id()).containsExactly(inB.id());
        }

        @Test
        @DisplayName("a class id from nowhere matches nothing rather than everything")
        void unknownScopeMatchesNothing() {
            var nowhere = new com.schoolmanagement.people.enrollment.ClassScope(null, UUID.randomUUID(), null);
            assertThat(as(() -> invoices.list(nowhere, null, PageRequest.of(0, 20))).content()).isEmpty();
            assertThat(as(() -> reports.defaulters(LocalDate.of(2026, 8, 1), nowhere)).rows()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Payments (FEE-8, FEE-9, FEE-11)")
    class Payments {

        private StudentDetail ayesha;

        @BeforeEach
        void billAStudent() {
            structure(new BigDecimal("5000.00"));
            ayesha = enrolledStudent("Ayesha");
            generate(APRIL);
        }

        @Test
        @DisplayName("a full payment settles the invoice")
        void fullPayment() {
            PaymentResponse receipt = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            assertThat(receipt.receiptNumber()).startsWith("RCP-");
            assertThat(receipt.amount()).isEqualTo("5000.00");

            InvoiceSummary invoice = onlyInvoiceFor(ayesha);
            assertThat(invoice.paidAmount()).isEqualTo("5000.00");
            assertThat(invoice.balanceAmount()).isEqualTo("0.00");
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
        }

        @Test
        @DisplayName("pay next bill early: makes the month after the latest bill, for this student only")
        void nextBillEarly() {
            StudentDetail bilal = enrolledStudent("Bilal");
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH, null, null, null, List.of())));

            GenerateInvoicesResponse made = as(() -> invoices.generateNext(ayesha.id()));

            assertThat(made.generated()).isEqualTo(1);
            assertThat(made.billingPeriod()).isEqualTo(MAY);
            assertThat(as(() -> invoices.forStudent(ayesha.id())))
                    .extracting(InvoiceSummary::billingPeriod).containsExactlyInAnyOrder(APRIL, MAY);
            // Bilal joined after April's run and was not touched.
            assertThat(as(() -> invoices.forStudent(bilal.id()))).isEmpty();
        }

        @Test
        @DisplayName("paying ahead to a month bills those months and pays them in one receipt")
        void payAheadToAMonth() {
            var preview = as(() -> payAhead.preview(ayesha.id(), JUNE, null));
            assertThat(preview.fromMonth()).isEqualTo(MAY);
            assertThat(preview.toMonth()).isEqualTo(JUNE);
            assertThat(preview.totalToPay()).isEqualTo("15000.00");
            // The preview saves nothing.
            assertThat(as(() -> invoices.forStudent(ayesha.id()))).hasSize(1);

            as(() -> payAhead.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("15000.00"), PaymentMethod.CASH, null, null, null, List.of()), JUNE));

            assertThat(as(() -> invoices.forStudent(ayesha.id())))
                    .extracting(InvoiceSummary::status).containsOnly(InvoiceStatus.PAID);
            assertThat(as(() -> invoices.feeSummary(ayesha.id())).dueNow()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("paying more than is due bills the next month and pays part of it")
        void payAheadByAmount() {
            as(() -> payAhead.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("7000.00"), PaymentMethod.CASH, null, null, null, List.of()), null));

            assertThat(as(() -> invoices.forStudent(ayesha.id())))
                    .extracting(InvoiceSummary::billingPeriod).containsExactlyInAnyOrder(APRIL, MAY);
            assertThat(as(() -> invoices.feeSummary(ayesha.id())).dueNow()).isEqualTo("3000.00");
        }

        @Test
        @DisplayName("a receipt keeps who brought the money, trimmed; blank means none")
        void recordsWhoBroughtTheMoney() {
            PaymentResponse first = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1000.00"), PaymentMethod.CASH,
                    null, null, null, List.of(), "  Ravi Kumar (uncle)  ")));
            PaymentResponse second = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1000.00"), PaymentMethod.CASH,
                    null, null, null, List.of(), "   ")));

            assertThat(first.receivedFrom()).isEqualTo("Ravi Kumar (uncle)");
            assertThat(second.receivedFrom()).isNull();
        }

        @Test
        @DisplayName("the counter summary: billed this year, paid so far and due now; no year totals for monthly fees")
        void counterSummary() {
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1500.00"), PaymentMethod.CASH, null, null, null, List.of())));

            var summary = as(() -> invoices.feeSummary(ayesha.id()));

            assertThat(summary.yearly()).isFalse();
            assertThat(summary.yearToPay()).isNull();
            assertThat(summary.billedThisYear()).isEqualTo("5000.00");
            assertThat(summary.paidThisYear()).isEqualTo("1500.00");
            assertThat(summary.dueNow()).isEqualTo("3500.00");
            assertThat(summary.nextDueDate()).isNotNull();
        }

        @Test
        @DisplayName("a receipt says who took the money, in the list as well as the receipt")
        void recordsWhoReceivedThePayment() {
            signInAsAccountant("Meena", "Rao");

            PaymentResponse receipt = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            assertThat(receipt.receivedByName()).isEqualTo("Meena Rao");
            assertThat(as(() -> payments.forStudent(ayesha.id())))
                    .extracting(PaymentResponse::receivedByName)
                    .containsExactly("Meena Rao");
        }

        @Test
        @DisplayName("the invoice list carries the discount and late fee, not just the total")
        void summaryCarriesDiscountAndFine() {
            InvoiceSummary invoice = onlyInvoiceFor(ayesha);

            assertThat(invoice.discountAmount()).isEqualTo("0.00");
            assertThat(invoice.fineAmount()).isEqualTo("0.00");
            assertThat(invoice.netAmount()).isEqualTo("5000.00");
        }

        @Test
        @DisplayName("FEE-9: a partial payment leaves a balance and a derived status")
        void partialPayment() {
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("2000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            InvoiceSummary invoice = onlyInvoiceFor(ayesha);
            assertThat(invoice.paidAmount()).isEqualTo("2000.00");
            assertThat(invoice.balanceAmount()).isEqualTo("3000.00");
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
        }

        @Test
        @DisplayName("several partial payments settle the invoice exactly")
        void partialPaymentsAddUp() {
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1500.50"), PaymentMethod.CASH,
                    null, null, null, List.of())));
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("2000.25"), PaymentMethod.CASH,
                    null, null, null, List.of())));
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("1499.25"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            // To the paisa. This is the arithmetic BigDecimal exists for:
            // the same sum in double would not land on exactly 5000.00.
            InvoiceSummary invoice = onlyInvoiceFor(ayesha);
            assertThat(invoice.paidAmount()).isEqualTo("5000.00");
            assertThat(invoice.balanceAmount()).isEqualTo("0.00");
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
        }

        @Test
        @DisplayName("overpaying is refused rather than held as credit")
        void refusesOverpayment() {
            // A parent wallet is FEE-17, deferred to v1.2. Silently keeping
            // the surplus would be the worst possible stand-in for it.
            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("9000.00"), PaymentMethod.CASH,
                    null, null, null, List.of()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("owes");
        }

        @Test
        @DisplayName("the database itself refuses an invoice paid past zero, whatever writes it (V30)")
        void balanceNeverBelowZeroInTheDatabase() {
            UUID invoiceId = onlyInvoiceFor(ayesha).id();

            // Around the services, as a careless script would: paid 1 more than
            // owed, the balance kept consistent with it, so only V30 objects.
            assertThatThrownBy(() -> as(() -> entityManager.createNativeQuery("""
                            UPDATE invoices
                               SET paid_amount = net_amount + 1, balance_amount = -1
                             WHERE uuid = :id
                            """).setParameter("id", invoiceId).executeUpdate()))
                    .hasStackTraceContaining("ck_invoices_balance_not_negative");

            InvoiceSummary unchanged = onlyInvoiceFor(ayesha);
            assertThat(unchanged.balanceAmount()).isEqualTo("5000.00");
            assertThat(unchanged.paidAmount()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("explicit allocations must sum to the payment")
        void allocationsMustBalance() {
            UUID invoiceId = onlyInvoiceFor(ayesha).id();

            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null,
                    List.of(new PaymentAllocationRequest(invoiceId, new BigDecimal("3000.00")))))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("must match exactly");
        }

        @Test
        @DisplayName("an allocation cannot exceed the invoice balance")
        void refusesOverAllocation() {
            UUID invoiceId = onlyInvoiceFor(ayesha).id();

            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("6000.00"), PaymentMethod.CASH,
                    null, null, null,
                    List.of(new PaymentAllocationRequest(invoiceId, new BigDecimal("6000.00")))))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("balance");
        }

        @Test
        @DisplayName("one payment settles several invoices oldest first")
        void spreadsAcrossInvoices() {
            generate(MAY);
            assertThat(as(() -> invoices.forStudent(ayesha.id()))).hasSize(2);

            PaymentResponse receipt = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("10000.00"), PaymentMethod.BANK_TRANSFER,
                    "TXN-1", null, null, List.of())));

            assertThat(receipt.allocations()).hasSize(2);
            assertThat(as(() -> invoices.forStudent(ayesha.id())))
                    .allSatisfy(i -> assertThat(i.status()).isEqualTo(InvoiceStatus.PAID));
        }

        @Test
        @DisplayName("a cheque without a reference number is refused")
        void chequeNeedsReference() {
            // Unreconcilable against a bank statement otherwise.
            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CHEQUE,
                    null, null, null, List.of()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("reference number");
        }

        @Test
        @DisplayName("a payment cannot be dated in the future")
        void refusesFutureDate() {
            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, LocalDate.now().plusDays(1), null, List.of()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("a payment cannot be allocated to another student's invoice")
        void cannotPayAnotherStudentsInvoice() {
            StudentDetail bilal = enrolledStudent("Bilal");
            generate(MAY);

            UUID ayeshasInvoice = as(() -> invoices.forStudent(ayesha.id())).getFirst().id();

            // Within the same school, but still another family's bill.
            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    bilal.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null,
                    List.of(new PaymentAllocationRequest(ayeshasInvoice,
                            new BigDecimal("5000.00")))))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("does not belong to");
        }

        @Test
        @DisplayName("paying a student with nothing outstanding is refused")
        void refusesPaymentWithNothingDue() {
            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("100.00"), PaymentMethod.CASH,
                    null, null, null, List.of()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no outstanding fee bills");
        }
    }

    @Nested
    @DisplayName("Reversal (FEE-12)")
    class Reversal {

        private StudentDetail ayesha;
        private PaymentResponse original;

        @BeforeEach
        void payOnce() {
            structure(new BigDecimal("5000.00"));
            ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            original = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));
        }

        @Test
        @DisplayName("a reversal restores the balance without deleting anything")
        void reversalRestoresBalance() {
            PaymentResponse reversal = as(() -> payments.reverse(
                    original.id(), new ReversePaymentRequest("Cheque bounced")));

            assertThat(reversal.amount()).isEqualTo("-5000.00");
            assertThat(reversal.reversal()).isTrue();
            assertThat(reversal.reversalOfReceipt()).isEqualTo(original.receiptNumber());

            InvoiceSummary invoice = onlyInvoiceFor(ayesha);
            assertThat(invoice.paidAmount()).isEqualTo("0.00");
            assertThat(invoice.balanceAmount()).isEqualTo("5000.00");

            // BOTH halves remain: the parent is holding the original receipt.
            assertThat(as(() -> payments.forStudent(ayesha.id()))).hasSize(2);
        }

        @Test
        @DisplayName("the original is marked reversed, not removed")
        void originalIsPreserved() {
            as(() -> payments.reverse(original.id(), new ReversePaymentRequest("Error")));

            PaymentResponse reloaded = as(() -> payments.get(original.id()));
            assertThat(reloaded.status()).isEqualTo(PaymentStatus.REVERSED);
            assertThat(reloaded.amount()).isEqualTo("5000.00");
        }

        @Test
        @DisplayName("a payment cannot be reversed twice")
        void refusesDoubleReversal() {
            as(() -> payments.reverse(original.id(), new ReversePaymentRequest("Error")));

            // uq_payments_reversal backs this up if two clerks race.
            assertThatThrownBy(() -> as(() -> payments.reverse(
                    original.id(), new ReversePaymentRequest("Again"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already been reversed");
        }

        @Test
        @DisplayName("a reversal cannot itself be reversed")
        void refusesReversingAReversal() {
            PaymentResponse reversal = as(() -> payments.reverse(
                    original.id(), new ReversePaymentRequest("Error")));

            assertThatThrownBy(() -> as(() -> payments.reverse(
                    reversal.id(), new ReversePaymentRequest("Undo the undo"))))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("after a reversal the student can pay again")
        void canPayAgainAfterReversal() {
            as(() -> payments.reverse(original.id(), new ReversePaymentRequest("Cheque bounced")));

            PaymentResponse second = as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            assertThat(second.amount()).isEqualTo("5000.00");
            assertThat(onlyInvoiceFor(ayesha).status()).isEqualTo(InvoiceStatus.PAID);
        }

        @Test
        @DisplayName("net collections exclude a reversed payment")
        void collectionsNetOffReversals() {
            as(() -> payments.reverse(original.id(), new ReversePaymentRequest("Bounced")));

            var summary = as(() -> reports.collections(
                    LocalDate.now().minusDays(1), LocalDate.now().plusDays(1)));

            // The signed amounts cancel, so no report has to special-case it.
            assertThat(summary.collected()).isEqualTo("0.00");
        }
    }

    @Nested
    @DisplayName("Voiding")
    class Voiding {

        @Test
        @DisplayName("an unpaid invoice can be voided with a reason")
        void voidsUnpaidInvoice() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            InvoiceResponse voided = as(() -> invoices.voidInvoice(
                    onlyInvoiceFor(ayesha).id(), new VoidInvoiceRequest("Billed in error")));

            assertThat(voided.status()).isEqualTo(InvoiceStatus.VOID);
            assertThat(voided.voidReason()).isEqualTo("Billed in error");
        }

        @Test
        @DisplayName("an invoice with payments against it cannot be voided")
        void refusesVoidingPaidInvoice() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("2000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            // The payment would be left allocated to a cancelled bill.
            assertThatThrownBy(() -> as(() -> invoices.voidInvoice(
                    onlyInvoiceFor(ayesha).id(), new VoidInvoiceRequest("Oops"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Reverse those first");
        }
    }

    @Nested
    @DisplayName("Reports")
    class Reports {

        @Test
        @DisplayName("defaulters are aged into buckets")
        void defaultersAreAged() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            // The April invoice is due on the 10th; ask long afterwards.
            var report = as(() -> reports.defaulters(LocalDate.of(2026, 8, 1)));

            assertThat(report.studentCount()).isEqualTo(1);
            assertThat(report.totalOutstanding()).isEqualTo("5000.00");
            assertThat(report.rows()).singleElement().satisfies(row -> {
                assertThat(row.studentName()).isEqualTo("Ayesha Pupil");
                // Due 2026-04-10, asked 2026-08-01: well over 90 days.
                assertThat(row.over90Days()).isEqualTo("5000.00");
                assertThat(row.oldestDebtDays()).isGreaterThan(90);
            });
        }

        @Test
        @DisplayName("a paid-up student is not a defaulter")
        void paidStudentsAreNotDefaulters() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            assertThat(as(() -> reports.defaulters(LocalDate.of(2026, 8, 1))).rows()).isEmpty();
        }

        @Test
        @DisplayName("the summary reconciles billed, collected and spent")
        void summaryReconciles() {
            structure(new BigDecimal("5000.00"));
            StudentDetail ayesha = enrolledStudent("Ayesha");
            generate(APRIL);

            as(() -> payments.record(new RecordPaymentRequest(
                    ayesha.id(), new BigDecimal("3000.00"), PaymentMethod.CASH,
                    null, null, null, List.of())));

            as(() -> expenses.record(new ExpenseRequest(
                    "Utilities", "Electricity", new BigDecimal("1200.00"),
                    LocalDate.now(), PaymentMethod.CASH, null, null, null)));

            var summary = as(() -> reports.collections(
                    LocalDate.now().minusDays(1), LocalDate.now().plusDays(1)));

            assertThat(summary.collected()).isEqualTo("3000.00");
            assertThat(summary.expenses()).isEqualTo("1200.00");
            assertThat(summary.netPosition()).isEqualTo("1800.00");
            assertThat(summary.outstanding()).isEqualTo("2000.00");
            assertThat(summary.collectedByMethod()).containsEntry("CASH", "3000.00");
        }

        @Test
        @DisplayName("an inverted date range is rejected")
        void rejectsInvertedRange() {
            assertThatThrownBy(() -> as(() -> reports.collections(
                    LocalDate.of(2026, 5, 1), LocalDate.of(2026, 4, 1))))
                    .isInstanceOf(BusinessRuleException.class);
        }
    }
}
