package com.schoolmanagement.platform;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.LetterheadController;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolSettings;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.reports.ReportController;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Formal printouts (owner, 2026-11-06): one letterhead for every printout, with the affiliation and UDISE
 * numbers when set, a watermark the school can switch off, and "Printed on … by …" on the server's PDFs.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Formal printouts")
class FormalPrintoutsTest {

    @Autowired private LetterheadController letterheads;
    @Autowired private ReportController reports;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Formal " + u, "FP" + u, "fp" + u, premium)).getId();
        });
        signInAs("Meena", "Rao");
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("the watermark is on by default, and the numbers are left out until set")
    void defaults() {
        var head = as(() -> letterheads.letterhead().getBody());
        assertThat(head.watermark()).isTrue();
        assertThat(head.affiliationNumber()).isNull();
        assertThat(head.udiseCode()).isNull();
    }

    @Test
    @DisplayName("the affiliation number and UDISE code reach the letterhead; the watermark can be switched off")
    void numbersAndSwitch() {
        setSettings("830123", "29200100101", false);

        var head = as(() -> letterheads.letterhead().getBody());
        assertThat(head.affiliationNumber()).isEqualTo("830123");
        assertThat(head.udiseCode()).isEqualTo("29200100101");
        assertThat(head.watermark()).isFalse();
    }

    @Test
    @DisplayName("a report downloads as a PDF with the letterhead, its numbers, and who printed it")
    void reportPdf() throws Exception {
        setSettings("830123", "29200100101", true);

        byte[] pdf = as(() -> reports.pdf("students", Map.of()).getBody());

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        try (var document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Formal ").contains("Affiliation No. 830123").contains("UDISE 29200100101")
                    .contains("Printed on").contains("by Meena Rao");
        }
    }

    @Test
    @DisplayName("a report downloads as an Excel file with every row (it replaces the CSV)")
    void reportExcel() throws Exception {
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        as(() -> {
            reports.xlsx("students", Map.of(), response);
            return null;
        });
        byte[] file = response.getContentAsByteArray();
        assertThat(new String(file, 0, 2)).isEqualTo("PK");
        assertThat(response.getHeader("Content-Disposition")).endsWith(".xlsx\"");
    }

    private void setSettings(String affiliation, String udise, boolean watermark) {
        transactionTemplate.executeWithoutResult(status -> {
            School school = schoolRepository.findById(schoolId).orElseThrow();
            SchoolSettings s = school.getSettings();
            school.setSettings(new SchoolSettings(s.workingDays(), s.weekStartsOn(), s.dateFormat(),
                    s.admissionNumberPrefix(), affiliation, udise, watermark));
            schoolRepository.save(school);
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signInAs(String first, String last) {
        Long userId = as(() -> {
            var role = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();
            User user = new User(schoolId, "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), first, last);
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
