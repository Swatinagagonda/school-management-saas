package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.dto.ConcessionList;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ConcessionResponse;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * Discounts (owner, 2026-12-07): the list with the total given, choice (a) -- a fixed amount names one fee item --
 * old fixed-on-every-fee discounts kept and marked, and a reason recorded when one is removed.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Discounts")
class DiscountsTest {

    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private StudentConcessionRepository concessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;

    private static final LocalDate START = LocalDate.of(2026, 4, 1);

    private Long schoolId;
    private SectionResponse section;
    private FeeHeadResponse tuition;
    private FeeHeadResponse transport;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", START, LocalDate.of(2027, 3, 31), true)));
        ClassResponse grade = as(() -> academics.createClass(new ClassRequest("Grade 2", 2, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        tuition = as(() -> setup.createHead(new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING, null, false, 0)));
        transport = as(() -> setup.createHead(new FeeHeadRequest("Transport", "TRANSPORT", FeeHeadType.RECURRING, null, false, 0)));
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 2 fees", grade.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("2000.00"), FeeFrequency.MONTHLY, 10),
                new FeeStructureItemRequest(transport.id(), new BigDecimal("800.00"), FeeFrequency.MONTHLY, 10)))));
        signInAsAccountant();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("(a): a fixed amount on every fee is refused; on one fee item, a percentage on every fee, or zero to excuse the late fee, all fine")
    void fixedNamesOneFeeItem() {
        StudentDetail ravi = enrolled("Ravi");
        assertThatThrownBy(() -> grant(ravi, null, ConcessionType.FIXED, "500.00"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("must be on one fee item");
        grant(ravi, tuition.id(), ConcessionType.FIXED, "500.00");
        grant(ravi, null, ConcessionType.PERCENTAGE, "10.00");
        grant(ravi, null, ConcessionType.FIXED, "0.00");
        assertThat(as(() -> setup.listConcessionsFor(ravi.id()))).hasSize(3);
    }

    @Test
    @DisplayName("the list: every discount with its student, the total taken off bills so far, and old fixed-on-every-fee ones marked")
    void list() {
        StudentDetail ravi = enrolled("Ravi");
        StudentDetail priya = enrolled("Priya");
        grant(ravi, tuition.id(), ConcessionType.PERCENTAGE, "10.00");
        ConcessionResponse old = grant(priya, tuition.id(), ConcessionType.FIXED, "300.00");
        // An old discount, made before choice (a): a fixed amount on every fee.
        as(() -> jdbc.update("UPDATE student_concessions SET fee_head_id = NULL WHERE uuid = ?", old.id()));
        as(() -> invoices.generate(new GenerateInvoicesRequest("2026-04", START, null, null)));

        ConcessionList list = as(() -> setup.allConcessions());
        assertThat(list.rows()).extracting(r -> r.concession().studentName()).containsExactly("Priya Pupil", "Ravi Pupil");
        assertThat(list.rows()).extracting(ConcessionList.Row::needsCheck).containsExactly(true, false);
        assertThat(list.needCheck()).isEqualTo(1);
        // Ravi 10% of 2000 = 200; Priya's old one comes off each line: 300 + 300 -- the very reason it is marked.
        assertThat(list.totalGiven()).isEqualTo("800.00");
    }

    @Test
    @DisplayName("removing a discount needs a reason, and the audit log keeps what it was, who and why")
    void removalReason() {
        StudentDetail ravi = enrolled("Ravi");
        ConcessionResponse given = grant(ravi, tuition.id(), ConcessionType.PERCENTAGE, "25.00");
        assertThatThrownBy(() -> as(() -> {
            setup.revokeConcession(given.id(), " ");
            return null;
        })).isInstanceOf(BusinessRuleException.class).hasMessageContaining("reason");
        assertThat(as(() -> setup.listConcessionsFor(ravi.id()))).hasSize(1);

        as(() -> {
            setup.revokeConcession(given.id(), "Sibling left the school");
            return null;
        });
        assertThat(as(() -> setup.listConcessionsFor(ravi.id()))).isEmpty();
        var row = as(() -> jdbc.queryForMap("SELECT user_id, old_value::text AS old, new_value::text AS new FROM audit_log "
                + "WHERE action = 'CONCESSION_REMOVED' AND entity_id = ?", given.id().toString()));
        assertThat(row.get("user_id")).isNotNull();
        assertThat((String) row.get("old")).contains("Ravi Pupil", "Tuition", "25.00");
        assertThat((String) row.get("new")).contains("Sibling left the school");
    }

    @Test
    @DisplayName("the school wall: another school's list is empty")
    void schoolWall() {
        StudentDetail ravi = enrolled("Ravi");
        grant(ravi, tuition.id(), ConcessionType.PERCENTAGE, "10.00");
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", START, LocalDate.of(2027, 3, 31), true)));
        assertThat(as(() -> setup.allConcessions()).rows()).isEmpty();
    }

    // =====================================================================

    private ConcessionResponse grant(StudentDetail student, UUID head, ConcessionType type, String value) {
        return as(() -> setup.grantConcession(new ConcessionRequest(student.id(), head, type, new BigDecimal(value),
                "Sibling", START, null, null)));
    }

    private StudentDetail enrolled(String first) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(first, "Pupil", LocalDate.of(2018, 1, 1),
                Gender.OTHER, START, null, null, null, null, null, null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private void signInAsAccountant() {
        Long id = as(() -> {
            var role = roleRepository.findSystemRoleByCode("ACCOUNTANT").orElseThrow();
            User user = new User(schoolId, "acc+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Asha", "Accounts");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal p = UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(id).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Discounts " + u, "DS" + u, "ds" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }
}
