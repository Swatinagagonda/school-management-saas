package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ConcessionResponse;
import com.schoolmanagement.finance.dto.DailyCollectionSheet;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeSettingsRequest;
import com.schoolmanagement.finance.dto.FeeSettingsResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.ReceiptPrint;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.ReversePaymentRequest;
import com.schoolmanagement.finance.dto.VoucherSheet;
import com.schoolmanagement.finance.dto.WaiveFineRequest;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.ClassScope;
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
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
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
 * STEP 2C: late fees, waivers, exemptions, printouts and the daily cash sheet.
 *
 * <p>Invoices here are for April 2026, due on the 10th. Every late-fee run is
 * given an explicit date, so the arithmetic is checked against the calendar
 * rather than against whatever day the suite happens to run.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Late fees and fee printouts")
class LateFeeAndPrintTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private LateFeeService lateFees;
    @Autowired private FeePrintService prints;
    @Autowired private LateFeeJob job;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private static final String APRIL = "2026-04";
    private static final LocalDate ISSUE = LocalDate.of(2026, 4, 1);
    private static final LocalDate DUE = LocalDate.of(2026, 4, 10);

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse section;

    @BeforeEach
    void setUpSchool() {
        schoolId = newSchool("Late");
        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        FeeHeadResponse tuition = as(() -> setup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 5 fees", grade.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"),
                        FeeFrequency.MONTHLY, 10)))));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        Long id = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "LF" + u, "lf" + u, premium)).getId();
        });
        TenantContext.runAs(id, () -> transactionTemplate.execute(s -> sessionRepository.save(
                new AcademicSession("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true))));
        return id;
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    /** A real persisted user with a seeded role, so waivers and receipts record who. */
    private void signInAs(String roleCode, String first) {
        Long userId = as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId,
                    first.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), first, "Test");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
        UserPrincipal principal = UserPrincipal.from(
                as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private StudentDetail enrolled(String first) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private void generateApril() {
        as(() -> invoices.generate(new GenerateInvoicesRequest(APRIL, ISSUE, null, null)));
    }

    private void rule(LateFeeMode mode, String amount, int grace, String max) {
        as(() -> lateFees.updateSettings(new FeeSettingsRequest(mode, new BigDecimal(amount), grace,
                max == null ? null : new BigDecimal(max),
                null, null, null, null, null, null, null)));
    }

    private void runOn(LocalDate date) {
        as(() -> invoices.refreshOverdueStatuses(date));
    }

    private InvoiceSummary invoiceOf(StudentDetail student) {
        List<InvoiceSummary> list = as(() -> invoices.forStudent(student.id()));
        assertThat(list).hasSize(1);
        return list.getFirst();
    }

    private PaymentResponse pay(StudentDetail student, String amount, PaymentMethod method) {
        return as(() -> payments.record(new RecordPaymentRequest(student.id(), new BigDecimal(amount),
                method, method == PaymentMethod.CASH ? null : "REF-" + amount, null, null, List.of())));
    }

    // =====================================================================

    @Nested
    @DisplayName("Applying the rule")
    class Applying {

        @Test
        @DisplayName("a fixed fine is added after the grace days and the invoice turns overdue")
        void fixedAfterGrace() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 5, null);

            runOn(LocalDate.of(2026, 4, 15));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");

            runOn(LocalDate.of(2026, 4, 16));
            InvoiceSummary late = invoiceOf(ravi);
            assertThat(late.fineAmount()).isEqualTo("200.00");
            assertThat(late.netAmount()).isEqualTo("5200.00");
            assertThat(late.balanceAmount()).isEqualTo("5200.00");
            assertThat(late.status()).isEqualTo(InvoiceStatus.OVERDUE);
        }

        @Test
        @DisplayName("a per-day fine grows with each day and stops at the maximum")
        void perDayCapped() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.PER_DAY, "10.00", 0, "150.00");

            runOn(DUE.plusDays(3));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("30.00");

            runOn(DUE.plusDays(60));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("150.00");
        }

        @Test
        @DisplayName("running twice on the same day charges nothing extra")
        void idempotent() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.PER_DAY, "10.00", 0, null);

            runOn(DUE.plusDays(5));
            runOn(DUE.plusDays(5));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("50.00");
            assertThat(job.runFor(schoolId, DUE.plusDays(5))).isZero();
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("50.00");
        }

        @Test
        @DisplayName("once the invoice is fully paid the fine stops growing")
        void stopsWhenPaid() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.PER_DAY, "10.00", 0, null);
            runOn(DUE.plusDays(2));

            pay(ravi, "5020.00", PaymentMethod.CASH);
            runOn(DUE.plusDays(30));

            InvoiceSummary paid = invoiceOf(ravi);
            assertThat(paid.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(paid.fineAmount()).isEqualTo("20.00");
            assertThat(paid.balanceAmount()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("a fine is never lowered below what has already been paid towards it")
        void neverBelowPaid() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "300.00", 0, null);
            runOn(DUE.plusDays(1));
            // 5000 principal plus 100 of the 300 fine.
            pay(ravi, "5100.00", PaymentMethod.CASH);

            rule(LateFeeMode.NONE, "0.00", 0, null);
            runOn(DUE.plusDays(2));

            InvoiceSummary invoice = invoiceOf(ravi);
            assertThat(invoice.fineAmount()).isEqualTo("100.00");
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
        }

        @Test
        @DisplayName("turning the rule off clears fines on unpaid invoices")
        void ruleOff() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            runOn(DUE.plusDays(1));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("200.00");

            rule(LateFeeMode.NONE, "0.00", 0, null);
            runOn(DUE.plusDays(1));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");
            assertThat(invoiceOf(ravi).status()).isEqualTo(InvoiceStatus.OVERDUE);
        }

        @Test
        @DisplayName("a late fee rule must have an amount")
        void amountRequired() {
            assertThatThrownBy(() -> rule(LateFeeMode.FIXED, "0.00", 0, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("greater than zero");
        }

        @Test
        @DisplayName("the IFSC is stored in capitals and the settings read back")
        void settingsRoundTrip() {
            FeeSettingsResponse saved = as(() -> lateFees.updateSettings(new FeeSettingsRequest(
                    LateFeeMode.PER_DAY, new BigDecimal("5.00"), 3, new BigDecimal("100.00"),
                    "State Bank of India", "Demo School", "12345678901", "sbin0001234",
                    "MG Road", "school@okaxis", "Pay by the 10th")));

            assertThat(saved.bankIfsc()).isEqualTo("SBIN0001234");
            FeeSettingsResponse read = as(() -> lateFees.settings());
            assertThat(read.lateFeeMode()).isEqualTo(LateFeeMode.PER_DAY);
            assertThat(read.lateFeeAmount()).isEqualTo("5.00");
            assertThat(read.lateFeeMax()).isEqualTo("100.00");
            assertThat(read.upiId()).isEqualTo("school@okaxis");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Waivers and exemptions")
    class WaiversAndExemptions {

        @Test
        @DisplayName("a waived fine stays at zero on every later run, and the reason is kept")
        void waiverSticks() {
            signInAs("SCHOOL_ADMIN", "Priya");
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.PER_DAY, "10.00", 0, null);
            runOn(DUE.plusDays(4));

            InvoiceResponse waived = as(() -> lateFees.waive(invoiceOf(ravi).id(),
                    new WaiveFineRequest("Parent was in hospital")));
            assertThat(waived.fineAmount()).isEqualTo("0.00");
            assertThat(waived.fineWaived()).isTrue();
            assertThat(waived.fineWaiveReason()).isEqualTo("Parent was in hospital");

            runOn(DUE.plusDays(40));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");
            assertThat(invoiceOf(ravi).fineWaived()).isTrue();
        }

        @Test
        @DisplayName("an invoice with no fine cannot be waived")
        void nothingToWaive() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();

            assertThatThrownBy(() -> as(() -> lateFees.waive(invoiceOf(ravi).id(),
                    new WaiveFineRequest("No reason"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no late fee");
        }

        @Test
        @DisplayName("an exempt concession clears existing fines at once and keeps them off")
        void exemptConcession() {
            StudentDetail ravi = enrolled("Ravi");
            StudentDetail meera = enrolled("Meera");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            runOn(DUE.plusDays(1));

            ConcessionResponse exemption = as(() -> setup.grantConcession(new ConcessionRequest(
                    ravi.id(), null, ConcessionType.FIXED, BigDecimal.ZERO,
                    "Single-parent family", LocalDate.of(2026, 4, 1), null, true)));
            assertThat(exemption.exemptLateFee()).isTrue();

            // Cleared straight away, with no per-invoice waiver.
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");
            assertThat(invoiceOf(ravi).fineWaived()).isFalse();
            runOn(DUE.plusDays(20));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");
            // Only Ravi is exempt.
            assertThat(invoiceOf(meera).fineAmount()).isEqualTo("200.00");

            // Revoking it brings the rule back for him.
            as(() -> {
                setup.revokeConcession(exemption.id(), "Left the staff"); // a reason since 2026-12-07
                return null;
            });
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("200.00");
        }

        @Test
        @DisplayName("an exemption only counts while it is active")
        void expiredExemption() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            as(() -> setup.grantConcession(new ConcessionRequest(
                    ravi.id(), null, ConcessionType.FIXED, BigDecimal.ZERO,
                    "Until April", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), true)));

            runOn(LocalDate.of(2026, 4, 20));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");

            runOn(LocalDate.of(2026, 5, 2));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("200.00");
        }

        @Test
        @DisplayName("a concession without the tick leaves the late fee alone")
        void ordinaryConcession() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            as(() -> setup.grantConcession(new ConcessionRequest(
                    ravi.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("10"),
                    "Sibling", LocalDate.of(2026, 4, 1), null, null)));

            runOn(DUE.plusDays(1));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("200.00");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Receipts, vouchers and the daily sheet")
    class Printouts {

        @Test
        @DisplayName("a receipt carries the letterhead, class, section and the amount in words")
        void receipt() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            PaymentResponse paid = pay(ravi, "2500.50", PaymentMethod.CASH);

            ReceiptPrint receipt = as(() -> prints.receipt(paid.id()));

            assertThat(receipt.school().name()).startsWith("Late ");
            assertThat(receipt.school().hasLogo()).isFalse();
            assertThat(receipt.className()).isEqualTo("Grade 5");
            assertThat(receipt.sectionName()).isEqualTo("A");
            assertThat(receipt.payment().receiptNumber()).isEqualTo(paid.receiptNumber());
            assertThat(receipt.payment().allocations()).hasSize(1);
            assertThat(receipt.amountInWords())
                    .isEqualTo("Rupees Two Thousand Five Hundred and Fifty Paise Only");
            // A receipt with all the information (owner, 2026-12-11): the school year, each fee by name, what is
            // still owed on all bills and what falls due next.
            assertThat(receipt.sessionName()).isNotBlank();
            assertThat(receipt.bills()).hasSize(1);
            assertThat(receipt.bills().get(0).invoiceNumber()).isEqualTo(receipt.payment().allocations().get(0).invoiceNumber());
            assertThat(receipt.bills().get(0).lines()).isNotEmpty();
            assertThat(receipt.bills().get(0).lines()).allSatisfy(line -> assertThat(line.name()).isNotBlank());
            BigDecimal owed = new BigDecimal(receipt.balanceDue());
            assertThat(owed).isEqualByComparingTo(new BigDecimal(receipt.payment().allocations().get(0).invoiceBalanceAfter()));
            if (owed.signum() > 0) {
                assertThat(new BigDecimal(receipt.nextDueAmount())).isEqualByComparingTo(owed);
                assertThat(receipt.nextDueLabel()).startsWith("Fee bill ");
                assertThat(receipt.nextDueDate()).isNotNull();
            }
        }

        @Test
        @DisplayName("a back-dated payment keeps its date; a future one is refused")
        void paymentDate() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();

            PaymentResponse backDated = as(() -> payments.record(new RecordPaymentRequest(ravi.id(),
                    new BigDecimal("1000.00"), PaymentMethod.CASH, null,
                    LocalDate.of(2026, 4, 5), null, List.of())));
            assertThat(backDated.paymentDate()).isEqualTo(LocalDate.of(2026, 4, 5));

            assertThatThrownBy(() -> as(() -> payments.record(new RecordPaymentRequest(ravi.id(),
                    new BigDecimal("1000.00"), PaymentMethod.CASH, null,
                    LocalDate.now().plusDays(2), null, List.of()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("vouchers for a period list unpaid invoices with bank details and the late amount")
        void vouchers() {
            StudentDetail ravi = enrolled("Ravi");
            StudentDetail meera = enrolled("Meera");
            StudentDetail kiran = enrolled("Kiran");
            generateApril();
            // Kiran pays before the rule exists, so owes nothing afterwards.
            pay(kiran, "5000.00", PaymentMethod.CASH);
            as(() -> lateFees.updateSettings(new FeeSettingsRequest(
                    LateFeeMode.FIXED, new BigDecimal("150.00"), 5, null,
                    "Canara Bank", "Demo School", "0123456789", "CNRB0000123", null,
                    "demo@okicici", "Bring this voucher")));
            as(() -> setup.grantConcession(new ConcessionRequest(
                    meera.id(), null, ConcessionType.FIXED, BigDecimal.ZERO,
                    "Exempt", LocalDate.of(2026, 4, 1), null, true)));

            VoucherSheet sheet = as(() -> prints.vouchers(APRIL,
                    new ClassScope(null, grade.id(), section.id())));

            // Kiran has paid, so only two vouchers.
            assertThat(sheet.vouchers()).hasSize(2);
            assertThat(sheet.bank().ifsc()).isEqualTo("CNRB0000123");
            assertThat(sheet.bank().upiId()).isEqualTo("demo@okicici");
            assertThat(sheet.voucherNote()).isEqualTo("Bring this voucher");
            assertThat(sheet.lateFee().mode()).isEqualTo(LateFeeMode.FIXED);

            VoucherSheet.Voucher forRavi = sheet.vouchers().stream()
                    .filter(v -> v.invoice().studentId().equals(ravi.id())).findFirst().orElseThrow();
            assertThat(forRavi.sectionName()).isEqualTo("A");
            // Saving the rule fined April's invoices at once: 5000 + 150.
            assertThat(forRavi.invoice().fineAmount()).isEqualTo("150.00");
            assertThat(forRavi.amountInWords()).isEqualTo("Rupees Five Thousand One Hundred Fifty Only");
            VoucherSheet.Voucher forMeera = sheet.vouchers().stream()
                    .filter(v -> v.invoice().studentId().equals(meera.id())).findFirst().orElseThrow();
            assertThat(forMeera.invoice().fineAmount()).isEqualTo("0.00");
            // April is long past, so the voucher makes no promise about a future late amount.
            assertThat(forRavi.lateFrom()).isNull();
            assertThat(forRavi.amountAfterDue()).isNull();
        }

        @Test
        @DisplayName("a voucher printed before the grace ends shows the amount after the due date")
        void voucherLateAmount() {
            StudentDetail ravi = enrolled("Ravi");
            LocalDate issue = LocalDate.now();
            String period = issue.toString().substring(0, 7);
            as(() -> invoices.generate(new GenerateInvoicesRequest(period, issue, null, null)));
            rule(LateFeeMode.FIXED, "150.00", 5, null);

            InvoiceSummary invoice = invoiceOf(ravi);
            VoucherSheet sheet = as(() -> prints.voucher(invoice.id()));
            VoucherSheet.Voucher voucher = sheet.vouchers().getFirst();

            assertThat(voucher.lateFrom()).isEqualTo(invoice.dueDate().plusDays(6));
            assertThat(voucher.amountAfterDue()).isEqualTo("5150.00");
        }

        @Test
        @DisplayName("the daily sheet totals by collector and by method, counting reversals")
        void dailySheet() {
            StudentDetail ravi = enrolled("Ravi");
            StudentDetail meera = enrolled("Meera");
            generateApril();

            signInAs("ACCOUNTANT", "Asha");
            pay(ravi, "1000.00", PaymentMethod.CASH);
            PaymentResponse upi = pay(meera, "2000.00", PaymentMethod.ONLINE);
            signInAs("SCHOOL_ADMIN", "Vikram");
            pay(ravi, "500.00", PaymentMethod.CASH);
            as(() -> payments.reverse(upi.id(), new ReversePaymentRequest("Bounced")));

            DailyCollectionSheet sheet = as(() -> payments.dailySheet(null, ClassScope.ALL));

            assertThat(sheet.receiptCount()).isEqualTo(4);
            assertThat(sheet.total()).isEqualTo("1500.00");
            assertThat(sheet.byMethod()).containsEntry("CASH", "1500.00").containsEntry("ONLINE", "0.00");
            assertThat(sheet.collectors()).extracting(DailyCollectionSheet.CollectorTotal::name)
                    .containsExactly("Asha Test", "Vikram Test");
            DailyCollectionSheet.CollectorTotal asha = sheet.collectors().getFirst();
            assertThat(asha.receiptCount()).isEqualTo(2);
            assertThat(asha.total()).isEqualTo("3000.00");
            DailyCollectionSheet.CollectorTotal vikram = sheet.collectors().get(1);
            assertThat(vikram.total()).isEqualTo("-1500.00");

            // A different day has nothing.
            DailyCollectionSheet yesterday = as(() -> payments.dailySheet(
                    sheet.date().minusDays(1), ClassScope.ALL));
            assertThat(yesterday.receiptCount()).isZero();
            assertThat(yesterday.total()).isEqualTo("0.00");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("School isolation")
    class Isolation {

        @Test
        @DisplayName("another school sees its own settings, not ours, and cannot print our receipt")
        void settingsAndReceipts() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            PaymentResponse paid = pay(ravi, "100.00", PaymentMethod.CASH);
            UUID invoiceId = invoiceOf(ravi).id();

            Long other = newSchool("Other");
            assertThat(in(other, () -> lateFees.settings()).lateFeeMode()).isEqualTo(LateFeeMode.NONE);
            assertThatThrownBy(() -> in(other, () -> prints.receipt(paid.id())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> in(other, () -> lateFees.waive(invoiceId,
                    new WaiveFineRequest("Not yours"))))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThat(in(other, () -> payments.dailySheet(null, ClassScope.ALL)).receiptCount()).isZero();
        }

        @Test
        @DisplayName("one school's late-fee run leaves another school's invoices alone")
        void runIsPerSchool() {
            StudentDetail ravi = enrolled("Ravi");
            generateApril();
            rule(LateFeeMode.FIXED, "200.00", 0, null);
            // Saving the rule applied it as of today; wind back to the due date.
            runOn(DUE);
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");

            Long other = newSchool("Other");
            job.runFor(other, DUE.plusDays(5));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("0.00");

            job.runFor(schoolId, DUE.plusDays(5));
            assertThat(invoiceOf(ravi).fineAmount()).isEqualTo("200.00");
        }
    }
}
