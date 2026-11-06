package com.schoolmanagement.people;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.enrollment.dto.PromotionPlanRequest;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.PromotionRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.StudentSummary;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** STEP 2B: admitting straight into a section, class in the list, and promotion. */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Admission and promotion")
class AdmissionAndPromotionTest {

    @Autowired private StudentService students;
    @Autowired private EnrollmentService enrollments;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private AcademicStructureService academics;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse class5;
    private ClassResponse class6;
    private SectionResponse fiveA;
    private SectionResponse sixA;
    private AcademicSession nextYear;
    private AcademicSession lastYear;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Adm " + u, "AD" + u, "ad" + u, premium)).getId();
        });
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        nextYear = as(() -> sessionRepository.save(new AcademicSession(
                "2027-2028", LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31), false)));
        lastYear = as(() -> sessionRepository.save(new AcademicSession(
                "2025-2026", LocalDate.of(2025, 4, 1), LocalDate.of(2026, 3, 31), false)));

        class5 = as(() -> academics.createClass(new ClassRequest("Class 5", 5, null)));
        class6 = as(() -> academics.createClass(new ClassRequest("Class 6", 6, null)));
        fiveA = as(() -> academics.createSection(class5.id(), new SectionRequest("A", 40, null)));
        sixA = as(() -> academics.createSection(class6.id(), new SectionRequest("A", 3, null)));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private StudentRequest admission(String first, UUID sectionId, String roll) {
        return new StudentRequest(first, "Rao", LocalDate.of(2016, 1, 1), Gender.FEMALE,
                LocalDate.of(2026, 4, 1), null, null, null, null, "Sunshine Nursery",
                null, null, null, null, List.of(), sectionId, roll);
    }

    private StudentSummary listed(UUID studentId) {
        return as(() -> students.search(null, null, null, null, PageRequest.of(0, 50))).content().stream()
                .filter(s -> s.id().equals(studentId)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("admitting with a section enrols the student in the same step, and the list shows the class")
    void admitsIntoSection() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), "7")));

        assertThat(asha.previousSchool()).isEqualTo("Sunshine Nursery");
        var now = as(() -> enrollments.currentFor(asha.id()));
        assertThat(now.rollNumber()).isEqualTo("7");

        StudentSummary row = listed(asha.id());
        assertThat(row.className()).isEqualTo("Class 5");
        assertThat(row.sectionName()).isEqualTo("A");
    }

    @Test
    @DisplayName("a student admitted without a section is listed with no class")
    void admitsWithoutSection() {
        StudentDetail diya = as(() -> students.admit(admission("Diya", null, null)));
        assertThat(listed(diya.id()).className()).isNull();
    }

    @Test
    @DisplayName("if the section is full, the admission is refused too, not left half done")
    void fullSectionRefusesAdmission() {
        for (int i = 0; i < 3; i++) {
            String name = "Six" + i;
            as(() -> students.admit(admission(name, sixA.id(), null)));
        }
        long before = as(() -> studentRepository.count());

        assertThatThrownBy(() -> as(() -> students.admit(admission("Fourth", sixA.id(), null))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("is full");
        assertThat(as(() -> studentRepository.count())).isEqualTo(before);
    }

    @Test
    @DisplayName("promotion places the ticked students in next year's section and leaves this year alone")
    void promotesChosenStudents() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), null)));
        StudentDetail bala = as(() -> students.admit(admission("Bala", fiveA.id(), null)));
        StudentDetail held = as(() -> students.admit(admission("Held", fiveA.id(), null)));

        var result = as(() -> enrollments.promote(new PromotionRequest(
                fiveA.id(), nextYear.getUuid(), sixA.id(), List.of(asha.id(), bala.id()))));

        assertThat(result.promoted()).isEqualTo(2);
        assertThat(result.skipped()).isEmpty();
        // This year's register is untouched: all three are still in 5 A.
        assertThat(as(() -> enrollments.roster(fiveA.id()))).hasSize(3);
        assertThat(as(() -> enrollmentRepository.countOccupiedSeats(
                academics.findSection(sixA.id()).getId(), nextYear.getId()))).isEqualTo(2);
        assertThat(held).isNotNull();
    }

    @Test
    @DisplayName("one choice per student: move up with a roll number, keep in the same class, or pass out")
    void promotesWithAChoicePerStudent() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), null)));
        StudentDetail bala = as(() -> students.admit(admission("Bala", fiveA.id(), null)));
        StudentDetail chitra = as(() -> students.admit(admission("Chitra", fiveA.id(), null)));
        StudentDetail dev = as(() -> students.admit(admission("Dev", fiveA.id(), null)));
        SectionResponse fiveB = as(() -> academics.createSection(class5.id(), new SectionRequest("B", 40, null)));

        var result = as(() -> enrollments.promotePlan(new PromotionPlanRequest(fiveA.id(), nextYear.getUuid(), List.of(
                new PromotionPlanRequest.Choice(asha.id(), PromotionPlanRequest.Action.MOVE_UP, sixA.id(), "1"),
                new PromotionPlanRequest.Choice(bala.id(), PromotionPlanRequest.Action.KEEP, fiveB.id(), "1"),
                new PromotionPlanRequest.Choice(chitra.id(), PromotionPlanRequest.Action.PASS_OUT, null, null)))));

        assertThat(result.movedUp()).isEqualTo(1);
        assertThat(result.kept()).isEqualTo(1);
        assertThat(result.passedOut()).isEqualTo(1);
        // Dev was not chosen: not placed yet. This year's class is unchanged for all four.
        assertThat(as(() -> enrollments.roster(fiveA.id()))).hasSize(4);
        var ashaNext = as(() -> enrollmentRepository.findByStudentIdAndSessionId(
                studentRepository.findByUuid(asha.id()).orElseThrow().getId(), nextYear.getId()).orElseThrow());
        assertThat(as(() -> ashaNext.getRollNumber())).isEqualTo("1");
        StudentDetail passed = as(() -> students.get(chitra.id()));
        assertThat(passed.status()).isEqualTo(StudentStatus.GRADUATED);
        assertThat(passed.leftOn()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(dev).isNotNull();
    }

    @Test
    @DisplayName("a kept student stays in the same class, and a roll number cannot be given twice in a section")
    void promotionPlanRules() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), null)));
        StudentDetail bala = as(() -> students.admit(admission("Bala", fiveA.id(), null)));

        assertThatThrownBy(() -> as(() -> enrollments.promotePlan(new PromotionPlanRequest(fiveA.id(), nextYear.getUuid(), List.of(
                new PromotionPlanRequest.Choice(asha.id(), PromotionPlanRequest.Action.KEEP, sixA.id(), null))))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("is kept in Class 5");
        assertThatThrownBy(() -> as(() -> enrollments.promotePlan(new PromotionPlanRequest(fiveA.id(), nextYear.getUuid(), List.of(
                new PromotionPlanRequest.Choice(asha.id(), PromotionPlanRequest.Action.MOVE_UP, sixA.id(), "7"),
                new PromotionPlanRequest.Choice(bala.id(), PromotionPlanRequest.Action.MOVE_UP, sixA.id(), "7"))))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Roll number 7 is given twice");
    }

    @Test
    @DisplayName("promoting twice skips the students already placed, and says why")
    void repeatPromotionSkips() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), null)));
        var request = new PromotionRequest(fiveA.id(), nextYear.getUuid(), sixA.id(), List.of(asha.id()));
        as(() -> enrollments.promote(request));

        var again = as(() -> enrollments.promote(request));

        assertThat(again.promoted()).isZero();
        assertThat(again.skipped()).singleElement()
                .satisfies(s -> assertThat(s.reason()).contains("Already placed in Class 6 - A"));
    }

    @Test
    @DisplayName("students not in the section are skipped, not moved")
    void strangersAreSkipped() {
        StudentDetail elsewhere = as(() -> students.admit(admission("Else", null, null)));
        var result = as(() -> enrollments.promote(new PromotionRequest(
                fiveA.id(), nextYear.getUuid(), sixA.id(), List.of(elsewhere.id()))));
        assertThat(result.promoted()).isZero();
        assertThat(result.skipped()).singleElement()
                .satisfies(s -> assertThat(s.reason()).contains("Not enrolled in Class 5 - A"));
    }

    @Test
    @DisplayName("only into a later session, and never beyond the target section's capacity")
    void promotionRules() {
        StudentDetail asha = as(() -> students.admit(admission("Asha", fiveA.id(), null)));
        assertThatThrownBy(() -> as(() -> enrollments.promote(new PromotionRequest(
                fiveA.id(), lastYear.getUuid(), sixA.id(), List.of(asha.id())))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("later session");

        List<UUID> four = new java.util.ArrayList<>(List.of(asha.id()));
        for (int i = 0; i < 3; i++) {
            String name = "Five" + i;
            four.add(as(() -> students.admit(admission(name, fiveA.id(), null))).id());
        }
        // 6 A holds three; four chosen: refused as a whole, nobody half-moved.
        assertThatThrownBy(() -> as(() -> enrollments.promote(new PromotionRequest(
                fiveA.id(), nextYear.getUuid(), sixA.id(), four))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("has room for 3 more");
        assertThat(as(() -> enrollmentRepository.countOccupiedSeats(
                academics.findSection(sixA.id()).getId(), nextYear.getId()))).isZero();
    }
}
