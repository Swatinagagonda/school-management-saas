package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.CopyResult;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FeeStructureResponse;
import com.schoolmanagement.finance.dto.LastYearFees;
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
 * Class fees: copy last school year's fee lists into this one (owner, 2026-12-07). Amounts, how often and due days
 * copied exactly; a class that already has fees this year is left alone; an archived fee head is left out.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Class fees: copy from last year")
class CopyClassFeesTest {

    @Autowired private FeeSetupService setup;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse five;
    private ClassResponse six;
    private ClassResponse seven;
    private FeeHeadResponse tuition;
    private FeeHeadResponse lab;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        AcademicSession last = as(() -> sessionRepository.save(new AcademicSession("2025-26",
                LocalDate.of(2025, 4, 1), LocalDate.of(2026, 3, 31), true)));
        five = as(() -> academics.createClass(new ClassRequest("Class 5", 5, null)));
        six = as(() -> academics.createClass(new ClassRequest("Class 6", 6, null)));
        seven = as(() -> academics.createClass(new ClassRequest("Class 7", 7, null)));
        tuition = as(() -> setup.createHead(new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING, null, false, 0)));
        lab = as(() -> setup.createHead(new FeeHeadRequest("Lab", "LAB", FeeHeadType.RECURRING, null, false, 0)));
        for (ClassResponse c : List.of(five, six, seven)) {
            as(() -> setup.createStructure(new FeeStructureRequest(c.name() + " fees", c.id(), null, List.of(
                    new FeeStructureItemRequest(tuition.id(), new BigDecimal("2500.50"), FeeFrequency.MONTHLY, 7),
                    new FeeStructureItemRequest(lab.id(), new BigDecimal("1200.00"), FeeFrequency.ANNUAL, 15)))));
        }
        // A new school year begins.
        as(() -> {
            AcademicSession old = sessionRepository.findById(last.getId()).orElseThrow();
            old.setCurrent(false);
            sessionRepository.saveAndFlush(old);
            return sessionRepository.save(new AcademicSession("2026-27", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));
        });
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("copies every class's fees exactly, and leaves a class that already has fees this year alone")
    void copiesExactly() {
        as(() -> setup.createStructure(new FeeStructureRequest("Class 6 new fees", six.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("3000.00"), FeeFrequency.MONTHLY, 10)))));
        LastYearFees before = as(() -> setup.lastYear());
        assertThat(before.sessionName()).isEqualTo("2025-26");
        assertThat(before.lists()).isEqualTo(3);
        assertThat(before.copyable()).isEqualTo(2);

        CopyResult result = as(() -> setup.copyFromLastYear());
        assertThat(result.copied()).isEqualTo(2);
        assertThat(result.skipped()).containsExactly("Class 6: already has fees this year");

        List<FeeStructureResponse> now = as(() -> setup.listStructures());
        assertThat(now).hasSize(3);
        FeeStructureResponse copied = now.stream().filter(s -> s.classId().equals(five.id())).findFirst().orElseThrow();
        assertThat(copied.items()).extracting(i -> i.feeHeadCode() + " " + i.amount() + " " + i.frequency() + " " + i.dueDayOfMonth())
                .containsExactlyInAnyOrder("TUITION 2500.50 MONTHLY 7", "LAB 1200.00 ANNUAL 15");
        FeeStructureResponse kept = now.stream().filter(s -> s.classId().equals(six.id())).findFirst().orElseThrow();
        assertThat(kept.items()).singleElement().extracting(i -> i.amount()).isEqualTo("3000.00");

        // Done once: nothing left to copy, and a second copy makes nothing.
        assertThat(as(() -> setup.lastYear()).copyable()).isZero();
        assertThat(as(() -> setup.copyFromLastYear()).copied()).isZero();
    }

    @Test
    @DisplayName("an archived fee head is left out of the copy")
    void archivedHeadLeftOut() {
        as(() -> {
            setup.deleteHead(lab.id());
            return null;
        });
        as(() -> setup.copyFromLastYear());
        FeeStructureResponse copied = as(() -> setup.listStructures()).stream()
                .filter(s -> s.classId().equals(seven.id())).findFirst().orElseThrow();
        assertThat(copied.items()).extracting(i -> i.feeHeadCode()).containsExactly("TUITION");
    }

    @Test
    @DisplayName("the school wall: another school sees no last year and copies nothing of this school's")
    void schoolWall() {
        Long mine = schoolId;
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        assertThat(as(() -> setup.lastYear()).sessionName()).isNull();
        assertThatThrownBy(() -> as(() -> setup.copyFromLastYear())).isInstanceOf(BusinessRuleException.class);
        schoolId = mine;
        assertThat(as(() -> setup.listStructures())).isEmpty();
    }

    @Test
    @DisplayName("a class's fees copied to another class with the usual save; the class must exist in this school")
    void copyToOtherClass() {
        as(() -> setup.copyFromLastYear());
        Long mine = schoolId;
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        assertThatThrownBy(() -> as(() -> setup.createStructure(new FeeStructureRequest("Theirs", five.id(), null, List.of()))))
                .isInstanceOf(ResourceNotFoundException.class);
        schoolId = mine;
    }

    // =====================================================================

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Copy fees " + u, "CF" + u, "cf" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }
}
