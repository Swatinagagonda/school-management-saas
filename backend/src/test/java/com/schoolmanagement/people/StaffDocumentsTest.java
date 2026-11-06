package com.schoolmanagement.people;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.document.DocumentAudience;
import com.schoolmanagement.people.document.DocumentService;
import com.schoolmanagement.people.document.StaffDocumentService;
import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentTypeResponse;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReceiveDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
import com.schoolmanagement.people.staff.JoiningFormService;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Staff documents (owner, 2026-11-07): the school's own Staff list beside the Students list, and for each
 * staff member what was received, by whom, original or copy, and which originals went back. No numbers.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff documents")
class StaffDocumentsTest {

    @Autowired private DocumentService documents;
    @Autowired private StaffDocumentService staffDocuments;
    @Autowired private JoiningFormService joiningForms;
    @Autowired private StaffService staffService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private UUID kavitha;
    private DocumentTypeResponse pan;
    private DocumentTypeResponse tc;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Staff docs " + u, "SD" + u, "sd" + u, premium)).getId();
        });
        signInAs("Meena", "Rao");
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        pan = as(() -> documents.add("PAN card", DocumentAudience.STAFF));
        tc = as(() -> documents.add("Previous school TC"));
        kavitha = as(() -> staffService.hire(new StaffRequest(
                "Kavitha", "Rao", Gender.FEMALE, "+919845011111", "TGT Science",
                StaffType.TEACHING, LocalDate.of(2026, 6, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, "Science", "MSc", 6, new BigDecimal("40000.00"), null)).id());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Staff list and the Students list are kept apart")
    void listsApart() {
        assertThat(as(() -> documents.list(DocumentAudience.STAFF))).extracting(DocumentTypeResponse::name).containsExactly("PAN card");
        assertThat(as(() -> documents.list())).extracting(DocumentTypeResponse::name).containsExactly("Previous school TC");
    }

    @Test
    @DisplayName("a staff document is received with the day, original or copy, and who; a student document cannot be")
    void receive() {
        List<StudentDocumentResponse> after = as(() -> staffDocuments.receive(kavitha, pan.id(),
                new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), true)));
        assertThat(after.getFirst().status()).isEqualTo("RECEIVED");
        assertThat(after.getFirst().receivedBy()).isEqualTo("Meena Rao");

        assertThatThrownBy(() -> as(() -> staffDocuments.receive(kavitha, tc.id(), new ReceiveDocumentRequest(null, true))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("only an original goes back; the receipt is offered once one is in")
    void returnAndReceipt() throws Exception {
        assertThatThrownBy(() -> as(() -> staffDocuments.proof(kavitha))).isInstanceOf(BusinessRuleException.class);
        as(() -> staffDocuments.receive(kavitha, pan.id(), new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), true)));

        var file = as(() -> staffDocuments.proof(kavitha));
        assertThat(file.fileName()).startsWith("Documents-Receipt-Kavitha-Rao-").endsWith(".pdf");
        try (var pdf = Loader.loadPDF(file.pdf())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("PAN card").contains("Original").contains("Employee no.");
        }
        assertThat(as(() -> staffDocuments.markReturned(kavitha, pan.id(), null)).getFirst().status()).isEqualTo("RETURNED");
    }

    @Test
    @DisplayName("the joining form is a PDF named with the person's name and employee number")
    void joiningForm() throws Exception {
        var file = as(() -> joiningForms.form(kavitha));
        assertThat(file.fileName()).startsWith("Joining-Form-Kavitha-Rao-").endsWith(".pdf");
        try (var pdf = Loader.loadPDF(file.pdf())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("Joining form").contains("TGT Science")
                    .doesNotContain("40000");
        }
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
