package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The campus limit, step 4: fees and money, and the dashboard (owner, 2026-12-01). An admin of campus A gets nothing
 * from campus B from any fee bill, payment, receipt, collection, expense, overdue, summary or dashboard endpoint, and
 * no error; every total adds up their campus only. The principal still sees the whole school.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Campus limit: fees, money and the dashboard")
class CampusLimitMoneyTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private SchoolRef school;
    private Long principal;
    private Long branchAdmin;
    private StudentRef studentA;
    private StudentRef studentB;
    private UUID invoiceA;
    private UUID invoiceB;
    private UUID paymentA;
    private UUID paymentB;
    private final String from = LocalDate.now().minusDays(1).toString();
    private final String to = LocalDate.now().plusDays(1).toString();

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Branch money");
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        branchAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        for (Long id : List.of(principal, branchAdmin)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
        UUID a = campus("North");
        UUID b = campus("South");
        studentA = fixture.admitted(school, "Asha");
        studentB = fixture.admitted(school, "Bina");
        as(() -> {
            place(studentA, a);
            place(studentB, b);
            return null;
        });
        invoiceA = invoice(studentA, "INV-A");
        invoiceB = invoice(studentB, "INV-B");
        paymentA = payment(studentA, "RCP-A", "300.00");
        paymentB = payment(studentB, "RCP-B", "500.00");
        as(() -> {
            expense("Chalk North", "70.00", a);
            expense("Chalk South", "90.00", b);
            expense("Roof for everyone", "110.00", null);
            return null;
        });

        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, EnumSet.of(AdminFeature.DASHBOARD_FULL,
                AdminFeature.FEES_VIEW, AdminFeature.FEES_COLLECT, AdminFeature.FEES_EDIT_PAYMENTS, AdminFeature.FEES_SETUP,
                AdminFeature.EXPENSES, AdminFeature.STAFF_SALARY, AdminFeature.REPORTS), a));
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("fee bills: their campus only; another campus's bill, voucher and a student's bills are not found")
    void feeBills() throws Exception {
        nothingFrom("/api/v1/fees/invoices?size=100", invoiceB.toString());
        assertThat(body(branchAdmin, "/api/v1/fees/invoices?size=100")).contains(invoiceA.toString());
        nothingFrom("/api/v1/fees/invoices/" + invoiceB, invoiceB.toString());
        nothingFrom("/api/v1/fees/invoices/" + invoiceB + "/voucher", "INV-B");
        nothingFrom("/api/v1/fees/invoices/students/" + studentB.uuid(), invoiceB.toString());
        nothingFrom("/api/v1/fees/concessions/students/" + studentB.uuid(), studentB.uuid().toString());
        nothingFrom("/api/v1/fees/structures", "zz-no-marker");
        assertThat(body(principal, "/api/v1/fees/invoices?size=100")).contains(invoiceA.toString(), invoiceB.toString());
    }

    @Test
    @DisplayName("payments and receipts: their campus only; another campus's payment, receipt and a student's payments are not found")
    void payments() throws Exception {
        nothingFrom("/api/v1/finance/payments?size=100", paymentB.toString());
        assertThat(body(branchAdmin, "/api/v1/finance/payments?size=100")).contains(paymentA.toString());
        nothingFrom("/api/v1/finance/payments/" + paymentB, paymentB.toString());
        nothingFrom("/api/v1/finance/payments/" + paymentB + "/receipt", "RCP-B");
        nothingFrom("/api/v1/finance/payments/students/" + studentB.uuid(), paymentB.toString());
        nothingFrom("/api/v1/online-payments", studentB.uuid().toString());
        assertThat(body(principal, "/api/v1/finance/payments?size=100")).contains(paymentA.toString(), paymentB.toString());
    }

    @Test
    @DisplayName("collections, the day's cash, expenses, overdue fees and the summary count their campus only")
    void totals() throws Exception {
        nothingFrom("/api/v1/finance/collections/daily?date=" + LocalDate.now(), "RCP-B");
        nothingFrom("/api/v1/finance/collections/daily/cash?date=" + LocalDate.now(), "RCP-B");
        String expenses = body(branchAdmin, "/api/v1/finance/expenses?from=" + from + "&to=" + to + "&size=100");
        assertThat(expenses).contains("Chalk North").doesNotContain("Chalk South", "Roof for everyone");
        nothingFrom("/api/v1/finance/defaulters", studentB.uuid().toString(), "Bina");

        assertThat(amount(branchAdmin, "/api/v1/finance/summary?from=" + from + "&to=" + to, "collected")).isEqualByComparingTo("300.00");
        assertThat(amount(principal, "/api/v1/finance/summary?from=" + from + "&to=" + to, "collected")).isEqualByComparingTo("800.00");
        assertThat(amount(branchAdmin, "/api/v1/finance/summary?from=" + from + "&to=" + to, "expenses")).isEqualByComparingTo("70.00");
    }

    @Test
    @DisplayName("the dashboard: Full school figures is their campus's figures; the principal's is the whole school")
    void dashboard() throws Exception {
        assertThat(year(branchAdmin)).isEqualByComparingTo("300.00");
        assertThat(year(principal)).isEqualByComparingTo("800.00");
        nothingFrom("/api/v1/dashboard/class-fees", "zz-no-marker");
        nothingFrom("/api/v1/dashboard/students", "zz-no-marker");
        assertThat(json.readTree(body(branchAdmin, "/api/v1/dashboard/students")).toString())
                .as("their campus's students only").doesNotContain("\"total\":2");
    }

    @Test
    @DisplayName("salary: a month's slips and prints answer without error for a branch admin")
    void salary() throws Exception {
        String period = LocalDate.now().toString().substring(0, 7);
        nothingFrom("/api/v1/payroll/months/" + period, "zz-no-marker");
        nothingFrom("/api/v1/payroll/months/" + period + "/print", "zz-no-marker");
    }

    // =====================================================================

    private void nothingFrom(String path, String... markers) throws Exception {
        MockHttpServletResponse reply = response(branchAdmin, path);
        assertThat(reply.getStatus()).as(path + " " + reply.getContentAsString()).isLessThan(500).isNotIn(400, 403);
        if (reply.getStatus() == 200) {
            String text = reply.getContentType() != null && reply.getContentType().contains("pdf") ? "" : reply.getContentAsString();
            assertThat(text).as(path).doesNotContain(markers);
        } else {
            assertThat(reply.getStatus()).as(path).isEqualTo(404);
        }
    }

    private BigDecimal year(Long userId) throws Exception {
        return new BigDecimal(json.readTree(body(userId, "/api/v1/dashboard/money")).get("income").get("year").asText());
    }

    private BigDecimal amount(Long userId, String path, String field) throws Exception {
        return new BigDecimal(json.readTree(body(userId, path)).get(field).asText());
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private void place(StudentRef student, UUID campus) {
        jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", campus, student.id());
    }

    private UUID invoice(StudentRef student, String number) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO invoices (uuid, school_id, student_id, session_id, invoice_number, billing_period, issue_date, due_date,
                    gross_amount, net_amount, balance_amount, status, created_at, updated_at)
                VALUES (?, ?, ?, (SELECT id FROM academic_sessions WHERE school_id = ? ORDER BY is_current DESC, id LIMIT 1),
                    ?, '2026-11', DATE '2026-11-01', DATE '2026-11-10', 1000, 1000, 1000, 'ISSUED', NOW(), NOW())""",
                id, school.id(), student.id(), school.id(), number + "-" + school.id()));
        return id;
    }

    private UUID payment(StudentRef student, String receipt, String amount) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO payments (uuid, school_id, student_id, receipt_number, amount, method, payment_date, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'CASH', CURRENT_DATE, 'COMPLETED', NOW(), NOW())""",
                id, school.id(), student.id(), receipt + "-" + school.id(), new BigDecimal(amount)));
        return id;
    }

    private void expense(String description, String amount, UUID campus) {
        jdbc.update("""
                INSERT INTO expenses (uuid, school_id, campus_id, category, description, amount, expense_date, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, (SELECT id FROM campuses WHERE uuid = ?), 'SUPPLIES', ?, ?, CURRENT_DATE, NOW(), NOW())""",
                school.id(), campus, description, new BigDecimal(amount));
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private MockHttpServletResponse response(Long userId, String path) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private String body(Long userId, String path) throws Exception {
        return response(userId, path).getContentAsString();
    }

    private String token(Long userId) {
        User user = as(() -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
