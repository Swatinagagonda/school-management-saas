package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FirstBillPreview;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PlanSettings;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Payment plans (owner, 2026-12-07; V79): a class fee list of yearly amounts billed Monthly, in Two terms or
 * Yearly; parts add up to exactly the year with the leftover in the last; the discount applied before splitting;
 * a mid-year joiner pays only the months left; never billed twice; per-charge lists exactly as before.
 *
 * <p>The school year runs April 2026 to March 2027 with 10 billing months, April to January, and terms due on
 * 15 June and 15 November.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Payment plans")
class PaymentPlansTest {

    @Autowired private FeePlanService plans;
    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private FeePrintService prints;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private StudentRepository studentRepository;
    @Autowired private StudentFeePlanRepository studentPlans;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private SchoolClock clock;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private MockMvc mvc;

    private static final LocalDate START = LocalDate.of(2026, 4, 1);
    private static final LocalDate TERM1 = LocalDate.of(2026, 6, 15);
    private static final LocalDate TERM2 = LocalDate.of(2026, 11, 15);
    /** April 2026 to January 2027: the ten billing months. */
    private static final List<String> TEN = List.of("2026-04", "2026-05", "2026-06", "2026-07", "2026-08",
            "2026-09", "2026-10", "2026-11", "2026-12", "2027-01");

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse section;
    private FeeHeadResponse tuition;
    private FeeHeadResponse admission;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", START, LocalDate.of(2027, 3, 31), true)));
        grade = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        tuition = as(() -> setup.createHead(new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING, null, false, 0)));
        admission = as(() -> setup.createHead(new FeeHeadRequest("Admission", "ADMISSION", FeeHeadType.ONE_TIME, null, false, 0)));
        // Yearly amounts: 41,500.07 for tuition, so ten parts leave seven paise for the last.
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 6 fees", grade.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("41500.07"), FeeFrequency.MONTHLY, 10),
                new FeeStructureItemRequest(admission.id(), new BigDecimal("5000.00"), FeeFrequency.ONE_TIME, 10)), true)));
        as(() -> plans.update(new PlanSettings(Set.of(FeePlan.MONTHLY, FeePlan.TWO_TERMS, FeePlan.YEARLY),
                FeePlan.MONTHLY, 10, TERM1, TERM2)));
        signInAsAccountant();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("splitting: parts rounded down to the paisa, the leftover in the last, always the exact total")
    void split() {
        assertThat(FeePlanSplit.split(new BigDecimal("100.00"), 3)).containsExactly(
                new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(FeePlanSplit.split(new BigDecimal("41500.07"), 10).stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("41500.07");
        // A discount never larger than its part, and the whole discount given.
        List<BigDecimal> parts = FeePlanSplit.split(new BigDecimal("0.03"), 3);
        List<BigDecimal> off = InvoiceService.splitDiscount(parts, new BigDecimal("0.02"));
        assertThat(off.stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("0.02");
        for (int i = 0; i < parts.size(); i++) {
            assertThat(off.get(i)).isLessThanOrEqualTo(parts.get(i));
        }
    }

    @Test
    @DisplayName("Monthly (the default): ten parts April to January add up to exactly the year; the admission fee once, in April")
    void monthly() {
        StudentDetail old = enrolled("Asha", LocalDate.of(2024, 6, 1));
        BigDecimal year = BigDecimal.ZERO;
        for (String month : TEN) {
            generate(month);
            year = year.add(net(old, month));
        }
        assertThat(net(old, "2026-04")).isEqualByComparingTo("9150.00"); // 4,150.00 + the 5,000 admission fee
        assertThat(net(old, "2026-05")).isEqualByComparingTo("4150.00");
        assertThat(net(old, "2027-01")).isEqualByComparingTo("4150.07"); // the leftover paise
        assertThat(year).isEqualByComparingTo("46500.07");
        generate("2027-02");
        assertThat(bill(old, "2027-02")).isNull();
    }

    @Test
    @DisplayName("Two terms: half on each term date, due on that date; nothing in the other months")
    void twoTerms() {
        StudentDetail ravi = enrolled("Ravi", LocalDate.of(2024, 6, 1));
        choose(ravi, FeePlan.TWO_TERMS);
        for (String month : TEN) {
            generate(month);
        }
        assertThat(net(ravi, "2026-06")).isEqualByComparingTo("20750.03");
        assertThat(net(ravi, "2026-11")).isEqualByComparingTo("20750.04");
        assertThat(bill(ravi, "2026-06").dueDate()).isEqualTo(TERM1);
        assertThat(bill(ravi, "2026-11").dueDate()).isEqualTo(TERM2);
        // April has only the admission fee; May nothing at all.
        assertThat(net(ravi, "2026-04")).isEqualByComparingTo("5000.00");
        assertThat(bill(ravi, "2026-05")).isNull();
    }

    @Test
    @DisplayName("Yearly: the whole year in April, once")
    void yearly() {
        StudentDetail meena = enrolled("Meena", LocalDate.of(2024, 6, 1));
        choose(meena, FeePlan.YEARLY);
        generate("2026-04");
        generate("2026-05");
        assertThat(net(meena, "2026-04")).isEqualByComparingTo("46500.07");
        assertThat(bill(meena, "2026-05")).isNull();
    }

    @Test
    @DisplayName("the discount comes off the year before splitting: 10% of the year, spread exactly over the parts")
    void discountBeforeSplitting() {
        StudentDetail kiran = enrolled("Kiran", LocalDate.of(2024, 6, 1));
        as(() -> setup.grantConcession(new ConcessionRequest(kiran.id(), tuition.id(), ConcessionType.PERCENTAGE,
                new BigDecimal("10.00"), "Sibling discount", START, null, null)));
        BigDecimal year = BigDecimal.ZERO;
        for (String month : TEN) {
            generate(month);
            year = year.add(net(kiran, month));
        }
        // 41,500.07 less 4,150.01 (10%, rounded) is 37,350.06; plus the 5,000 admission fee.
        assertThat(year).isEqualByComparingTo("42350.06");
    }

    @Test
    @DisplayName("mid-year (option b): joined in December, Monthly pays December and January only; Two terms past both dates and Yearly the months-left share in December")
    void midYear() {
        StudentDetail monthly = enrolled("Dev", LocalDate.of(2026, 12, 5));
        StudentDetail terms = enrolled("Esha", LocalDate.of(2026, 12, 5));
        StudentDetail yearly = enrolled("Farah", LocalDate.of(2026, 12, 5));
        choose(terms, FeePlan.TWO_TERMS);
        choose(yearly, FeePlan.YEARLY);
        // The runs from November on: earlier months were billed before these students existed.
        for (String month : TEN.subList(7, 10)) {
            generate(month);
        }
        assertThat(bill(monthly, "2026-11")).isNull();
        assertThat(net(monthly, "2026-12")).isEqualByComparingTo("4150.00");
        assertThat(net(monthly, "2027-01")).isEqualByComparingTo("4150.07");
        // Both term dates passed (owner, 2026-12-11, "ok a"): the months-left share in December, not nothing.
        assertThat(net(terms, "2026-12")).isEqualByComparingTo("8300.07");
        assertThat(bill(terms, "2027-01")).isNull();
        assertThat(net(yearly, "2026-12")).isEqualByComparingTo("8300.07");
        assertThat(bill(yearly, "2027-01")).isNull();
        // How the year to pay is made up (owner, 2026-12-11): the whole year, and the months left from December.
        var year = as(() -> plans.studentPlan(monthly.id())).year();
        assertThat(year.monthsLeft()).isEqualTo(2);
        assertThat(year.monthsInYear()).isEqualTo(10);
        assertThat(year.from()).isEqualTo("2026-12");
        assertThat(year.to()).isEqualTo("2027-01");
        assertThat(year.monthsAmount()).isEqualTo("8300.07");
        assertThat(new BigDecimal(year.yearFees())).isGreaterThan(new BigDecimal(year.monthsAmount()));
    }

    @Test
    @DisplayName("a receipt on yearly fees shows the year's fees, paid so far and what remains, months not yet billed included")
    void receiptYearTotals() {
        StudentDetail tara = enrolled("Tara", LocalDate.of(2024, 6, 1));
        generate("2026-04");
        InvoiceSummary april = bill(tara, "2026-04");
        BigDecimal due = new BigDecimal(april.balanceAmount());
        com.schoolmanagement.finance.dto.PaymentResponse paid = as(() -> payments.record(
                new com.schoolmanagement.finance.dto.RecordPaymentRequest(tara.id(), due, PaymentMethod.CASH, null, null, null, List.of())));
        var receipt = as(() -> prints.receipt(paid.id()));
        String year = as(() -> plans.studentPlan(tara.id())).yearToPay();
        assertThat(receipt.yearToPay()).isEqualTo(year);
        assertThat(new BigDecimal(receipt.paidThisYear())).isEqualByComparingTo(due);
        assertThat(new BigDecimal(receipt.remainingThisYear())).isEqualByComparingTo(new BigDecimal(year).subtract(due));
        assertThat(new BigDecimal(receipt.remainingThisYear())).isPositive();
    }

    @Test
    @DisplayName("never billed twice: a second run for the same month skips everyone already billed")
    void neverTwice() {
        StudentDetail asha = enrolled("Asha", LocalDate.of(2024, 6, 1));
        generate("2026-05");
        assertThat(generate("2026-05").skippedAlreadyInvoiced()).isEqualTo(1);
        assertThat(as(() -> invoices.forStudent(asha.id()))).hasSize(1);
    }

    @Test
    @DisplayName("a per-charge list is billed exactly as before, whatever the school's plans say")
    void perChargeUnchanged() {
        ClassResponse other = as(() -> academics.createClass(new ClassRequest("Grade 7", 7, null)));
        SectionResponse otherSection = as(() -> academics.createSection(other.id(), new SectionRequest("A", 40, null)));
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 7 fees", other.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("3000.00"), FeeFrequency.MONTHLY, 10)))));
        as(() -> plans.update(new PlanSettings(Set.of(FeePlan.TWO_TERMS, FeePlan.YEARLY), FeePlan.YEARLY, 10, TERM1, TERM2)));
        StudentDetail gita = as(() -> students.admit(request("Gita", LocalDate.of(2024, 6, 1))));
        as(() -> enrollments.enrol(new EnrollmentRequest(gita.id(), otherSection.id(), null, null)));
        generate("2026-05");
        assertThat(net(gita, "2026-05")).isEqualByComparingTo("3000.00");
        assertThat(as(() -> setup.listStructures()).stream().filter(s -> s.classId().equals(other.id())).findFirst()
                .orElseThrow().amountsYearly()).isFalse();
    }

    @Test
    @DisplayName("a new student's first bill shows the plan's note: \"Billed from <month>: 2 of 10 months\"")
    void firstBillNote() {
        // A school year built around today, eight months in, so this month is mid-year.
        Long first = schoolId;
        schoolId = newSchool();
        LocalDate today = as(() -> clock.today());
        LocalDate start = YearMonth.from(today).minusMonths(8).atDay(1);
        as(() -> sessionRepository.save(new AcademicSession("This year", start, start.plusYears(1).minusDays(1), true)));
        ClassResponse g = as(() -> academics.createClass(new ClassRequest("Grade 1", 1, null)));
        SectionResponse s = as(() -> academics.createSection(g.id(), new SectionRequest("A", 40, null)));
        FeeHeadResponse t = as(() -> setup.createHead(new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING, null, false, 0)));
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 1 fees", g.id(), null, List.of(
                new FeeStructureItemRequest(t.id(), new BigDecimal("10000.00"), FeeFrequency.MONTHLY, 10)), true)));
        as(() -> plans.update(new PlanSettings(Set.of(FeePlan.MONTHLY), FeePlan.MONTHLY, 10, null, null)));
        StudentDetail nila = as(() -> students.admit(request("Nila", today)));
        as(() -> enrollments.enrol(new EnrollmentRequest(nila.id(), s.id(), null, null)));
        FirstBillPreview preview = as(() -> invoices.firstBillPreview(nila.id()));
        String month = YearMonth.from(today).getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
        assertThat(preview.planNote()).isEqualTo("Billed from " + month + ": 2 of 10 months");
        assertThat(preview.netAmount()).isEqualTo("1000.00");
        schoolId = first;
    }

    @Test
    @DisplayName("settings: the default must be allowed; Two terms needs both dates in order inside the year; months must fit")
    void settingsRules() {
        assertThatThrownBy(() -> as(() -> plans.update(new PlanSettings(Set.of(FeePlan.MONTHLY), FeePlan.YEARLY, 10, null, null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("default plan");
        assertThatThrownBy(() -> as(() -> plans.update(new PlanSettings(Set.of(FeePlan.TWO_TERMS), FeePlan.TWO_TERMS, 10, TERM2, TERM1))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Term 1 must be due before Term 2");
        assertThatThrownBy(() -> as(() -> plans.update(new PlanSettings(Set.of(FeePlan.TWO_TERMS), FeePlan.TWO_TERMS, 10, TERM1, null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("both term due dates");
        assertThat(as(() -> plans.settings()).billingMonths()).isEqualTo(10);
    }

    @Test
    @DisplayName("the school wall: another school sees none of this school's student plans and keeps its own settings")
    void schoolWall() {
        StudentDetail ravi = enrolled("Ravi", LocalDate.of(2024, 6, 1));
        choose(ravi, FeePlan.TWO_TERMS);
        Long mine = schoolId;
        schoolId = newSchool();
        assertThat(as(() -> studentPlans.findAll())).isEmpty();
        assertThat(as(() -> plans.settings()).billingMonths()).isEqualTo(12);
        schoolId = mine;
        assertThat(as(() -> studentPlans.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("over the wire: only Fee setup changes the plans")
    void whoMay() throws Exception {
        String body = "{\"allowed\":[\"MONTHLY\"],\"defaultPlan\":\"MONTHLY\",\"billingMonths\":10}";
        mvc.perform(put("/api/v1/fees/plans/settings").header("Authorization", token("TEACHER"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/fees/plans/settings").header("Authorization", token("ACCOUNTANT"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("own plan (step 6): three typed parts on their dates, each exactly as typed, the year exactly paid")
    void ownPlan() {
        StudentDetail ravi = enrolled("Ravi", LocalDate.of(2024, 6, 1));
        var view = as(() -> plans.choose(ravi.id(), new com.schoolmanagement.finance.dto.StudentPlan.Choice(FeePlan.OWN, List.of(
                part("20000.00", "2026-05-10"), part("15000.00", "2026-08-10"), part("6500.07", "2026-12-10")))));
        assertThat(view.plan()).isEqualTo(FeePlan.OWN);
        assertThat(view.yearToPay()).isEqualTo("41500.07");
        for (String month : TEN) {
            generate(month);
        }
        assertThat(net(ravi, "2026-04")).isEqualByComparingTo("5000.00"); // the admission fee only
        assertThat(net(ravi, "2026-05")).isEqualByComparingTo("20000.00");
        assertThat(bill(ravi, "2026-05").dueDate()).isEqualTo(LocalDate.of(2026, 5, 10));
        assertThat(bill(ravi, "2026-06")).isNull();
        assertThat(net(ravi, "2026-08")).isEqualByComparingTo("15000.00");
        assertThat(net(ravi, "2026-12")).isEqualByComparingTo("6500.07");
    }

    @Test
    @DisplayName("own plan: the parts must match the year after discounts exactly, be in order one a month, inside the year")
    void ownPlanRules() {
        StudentDetail kiran = enrolled("Kiran", LocalDate.of(2024, 6, 1));
        as(() -> setup.grantConcession(new ConcessionRequest(kiran.id(), tuition.id(), ConcessionType.PERCENTAGE,
                new BigDecimal("10.00"), "Sibling discount", START, null, null)));
        assertThat(as(() -> plans.studentPlan(kiran.id())).yearToPay()).isEqualTo("37350.06");
        var year = as(() -> plans.studentPlan(kiran.id())).year();
        assertThat(year.monthsLeft()).isEqualTo(year.monthsInYear());
        assertThat(new BigDecimal(year.discount())).isPositive();
        assertThat(new BigDecimal(year.monthsAmount()).subtract(new BigDecimal(year.discount()))).isEqualByComparingTo("37350.06");
        assertThatThrownBy(() -> own(kiran, part("30000.00", "2026-05-10"), part("7350.00", "2026-08-10")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("must match exactly");
        assertThatThrownBy(() -> own(kiran, part("30000.00", "2026-08-10"), part("7350.06", "2026-05-10")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("in order");
        assertThatThrownBy(() -> own(kiran, part("37350.06", "2027-06-10")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("inside this school year");
        own(kiran, part("30000.00", "2026-05-10"), part("7350.06", "2026-08-10"));
        assertThat(as(() -> plans.studentPlan(kiran.id())).parts()).hasSize(2);
    }

    @Test
    @DisplayName("the plan is settled once a bill is made this year: changing it then is refused, so nothing is billed twice")
    void settledOnceBilled() {
        StudentDetail asha = enrolled("Asha", LocalDate.of(2024, 6, 1));
        as(() -> plans.choose(asha.id(), new com.schoolmanagement.finance.dto.StudentPlan.Choice(FeePlan.YEARLY, null)));
        generate("2026-04");
        assertThat(as(() -> plans.studentPlan(asha.id())).settled()).isTrue();
        assertThatThrownBy(() -> as(() -> plans.choose(asha.id(), new com.schoolmanagement.finance.dto.StudentPlan.Choice(FeePlan.MONTHLY, null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("cannot change now");
    }

    @Test
    @DisplayName("a school plan must be one the school allows; an own plan is always possible")
    void allowedPlans() {
        as(() -> plans.update(new PlanSettings(Set.of(FeePlan.MONTHLY), FeePlan.MONTHLY, 10, null, null)));
        StudentDetail dev = enrolled("Dev", LocalDate.of(2024, 6, 1));
        assertThatThrownBy(() -> as(() -> plans.choose(dev.id(), new com.schoolmanagement.finance.dto.StudentPlan.Choice(FeePlan.YEARLY, null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("does not offer");
        own(dev, part("41500.07", "2026-05-10"));
        assertThat(as(() -> plans.studentPlan(dev.id())).plan()).isEqualTo(FeePlan.OWN);
    }

    @Test
    @DisplayName("over the wire: the teacher cannot choose a plan; whoever collects fees can")
    void whoChooses() throws Exception {
        StudentDetail esha = enrolled("Esha", LocalDate.of(2024, 6, 1));
        String body = "{\"plan\":\"YEARLY\"}";
        String path = "/api/v1/fees/plans/students/" + esha.id();
        mvc.perform(put(path).header("Authorization", token("TEACHER")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put(path).header("Authorization", token("ACCOUNTANT")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    // =====================================================================

    private static com.schoolmanagement.finance.dto.StudentPlan.Part part(String amount, String due) {
        return new com.schoolmanagement.finance.dto.StudentPlan.Part(new BigDecimal(amount), LocalDate.parse(due));
    }

    private void own(StudentDetail student, com.schoolmanagement.finance.dto.StudentPlan.Part... parts) {
        as(() -> plans.choose(student.id(), new com.schoolmanagement.finance.dto.StudentPlan.Choice(FeePlan.OWN, List.of(parts))));
    }

    private void choose(StudentDetail student, FeePlan plan) {
        as(() -> {
            var s = studentRepository.findByUuid(student.id()).orElseThrow();
            var session = sessionRepository.findByCurrentTrue().orElseThrow();
            return studentPlans.save(new StudentFeePlan(s, session, plan));
        });
    }

    private InvoiceSummary bill(StudentDetail student, String period) {
        return as(() -> invoices.forStudent(student.id())).stream()
                .filter(b -> b.billingPeriod().equals(period)).findFirst().orElse(null);
    }

    private BigDecimal net(StudentDetail student, String period) {
        InvoiceSummary b = bill(student, period);
        if (b == null) {
            return BigDecimal.ZERO;
        }
        InvoiceResponse full = as(() -> invoices.get(b.id()));
        return new BigDecimal(full.grossAmount()).subtract(new BigDecimal(full.discountAmount()));
    }

    private com.schoolmanagement.finance.dto.GenerateInvoicesResponse generate(String period) {
        return as(() -> invoices.generate(new GenerateInvoicesRequest(period, LocalDate.parse(period + "-01"), null, null)));
    }

    private StudentRequest request(String first, LocalDate admitted) {
        return new StudentRequest(first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER, admitted,
                null, null, null, null, null, null, null, null, null, List.of(), null, null);
    }

    private StudentDetail enrolled(String first, LocalDate admitted) {
        StudentDetail s = as(() -> students.admit(request(first, admitted)));
        as(() -> enrollments.enrol(new EnrollmentRequest(s.id(), section.id(), null, null)));
        return s;
    }

    private void signInAsAccountant() {
        User user = accountant("ACCOUNTANT");
        UserPrincipal p = UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(user.getId()).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    }

    private User accountant(String roleCode) {
        return as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User created = new User(schoolId, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Test", "User");
            created.addRole(role);
            return userRepository.save(created);
        });
    }

    private String token(String roleCode) {
        User user = accountant(roleCode);
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Plans " + u, "PL" + u, "pl" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }
}
