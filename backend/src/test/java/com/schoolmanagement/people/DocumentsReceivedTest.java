package com.schoolmanagement.people;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.document.DocumentService;
import com.schoolmanagement.people.document.dto.DocumentDtos.DocumentTypeResponse;
import com.schoolmanagement.people.document.dto.DocumentDtos.ReceiveDocumentRequest;
import com.schoolmanagement.people.document.dto.DocumentDtos.StudentDocumentResponse;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Documents received (owner, 2026-11-06): the school's own list, and for a student what was received, by
 * whom, original or copy, and which originals went back. Only the record: no numbers, no scans.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Documents received")
class DocumentsReceivedTest {

    @Autowired private DocumentService documents;
    @Autowired private com.schoolmanagement.people.document.DocumentsProofService proofs;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private StudentDetail asha;
    private DocumentTypeResponse tc;
    private DocumentTypeResponse photos;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Docs " + u, "DO" + u, "do" + u, premium)).getId();
        });
        signInAs("Meena", "Rao");
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        tc = as(() -> documents.add("Previous school TC"));
        photos = as(() -> documents.add("Photos"));
        asha = as(() -> students.admit(new StudentRequest("Asha", "Rao", LocalDate.of(2016, 1, 1), Gender.FEMALE,
                LocalDate.of(2026, 6, 1), null, null, null, null, null, null, null, null, null, List.of(), null, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("each document starts not received; receiving records the day, original or copy, and who")
    void receive() {
        assertThat(as(() -> documents.forStudent(asha.id()))).extracting(StudentDocumentResponse::status)
                .containsExactly("NOT_RECEIVED", "NOT_RECEIVED");

        List<StudentDocumentResponse> after = as(() -> documents.receive(asha.id(), tc.id(),
                new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), true)));

        StudentDocumentResponse row = after.getFirst();
        assertThat(row.status()).isEqualTo("RECEIVED");
        assertThat(row.original()).isTrue();
        assertThat(row.receivedOn()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(row.receivedBy()).isEqualTo("Meena Rao");
    }

    @Test
    @DisplayName("an original can be returned; a copy cannot, it stays with the school")
    void returnOriginalsOnly() {
        as(() -> documents.receive(asha.id(), tc.id(), new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), true)));
        as(() -> documents.receive(asha.id(), photos.id(), new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), false)));

        List<StudentDocumentResponse> after = as(() -> documents.markReturned(asha.id(), tc.id(), LocalDate.of(2026, 10, 31)));
        assertThat(after.getFirst().status()).isEqualTo("RETURNED");
        assertThat(after.getFirst().returnedBy()).isEqualTo("Meena Rao");

        assertThatThrownBy(() -> as(() -> documents.markReturned(asha.id(), photos.id(), null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only an original is returned");
    }

    @Test
    @DisplayName("a document a student has on record is archived when removed from the list, and stays on their record")
    void removingKeepsHistory() {
        as(() -> documents.receive(asha.id(), tc.id(), new ReceiveDocumentRequest(null, true)));

        as(() -> {
            documents.remove(tc.id());
            documents.remove(photos.id());
            return null;
        });

        assertThat(as(() -> documents.list())).isEmpty();
        assertThat(as(() -> documents.forStudent(asha.id())))
                .singleElement()
                .satisfies(row -> {
                    assertThat(row.name()).isEqualTo("Previous school TC");
                    assertThat(row.archived()).isTrue();
                    assertThat(row.status()).isEqualTo("RECEIVED");
                });
    }

    @Test
    @DisplayName("a document cannot be received on a future day")
    void noFutureDay() {
        assertThatThrownBy(() -> as(() -> documents.receive(asha.id(), tc.id(),
                new ReceiveDocumentRequest(LocalDate.now().plusDays(3), true))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("the proof PDF is offered once one document is in, and lists the rest as not received yet")
    void proof() throws Exception {
        assertThatThrownBy(() -> as(() -> proofs.proof(asha.id())))
                .isInstanceOf(BusinessRuleException.class);

        as(() -> documents.receive(asha.id(), tc.id(), new ReceiveDocumentRequest(LocalDate.of(2026, 6, 1), true)));
        var file = as(() -> proofs.proof(asha.id()));

        assertThat(file.fileName()).startsWith("Documents-Receipt-Asha-Rao-").endsWith(".pdf");
        try (var pdf = org.apache.pdfbox.Loader.loadPDF(file.pdf())) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertThat(text).contains("Documents received").contains("Previous school TC").contains("Original")
                    .contains("01-06-2026").contains("Photos").contains("Not received yet").contains("by Meena Rao");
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
