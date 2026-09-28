package com.schoolmanagement.portal;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * The portal's single choke point.
 *
 * <p>Everything a parent or student reads passes through
 * {@link PortalAccessResolver}; if these tests hold, no child id in a URL
 * reaches the attendance, result, fee or timetable services unverified.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Portal access resolution")
class PortalAccessResolverTest {

    @Autowired private PortalAccessResolver resolver;
    @Autowired private StudentGuardianRepository links;
    @Autowired private PortalAccountService accounts;
    @Autowired private StudentRepository students;
    @Autowired private TransactionTemplate tx;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationContext context;

    private PortalWorld world;

    @BeforeAll
    void buildWorld() {
        world = new PortalWorld(context);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // Parents
    // =====================================================================

    @Nested
    @DisplayName("a parent")
    class Parent {

        @Test
        @DisplayName("sees exactly the children linked with access on, including a graduate (D7), never an archived one")
        void childrenList() {
            List<UUID> visible = world.as(world.school, world.motherUser, () ->
                    resolver.children().stream().map(link -> link.getStudent().getUuid()).toList());

            assertThat(visible).containsExactlyInAnyOrder(world.ayesha.uuid(), world.ella.uuid());
        }

        @Test
        @DisplayName("resolves their own child, with the link it was reached through")
        void ownChild() {
            StudentGuardian link = world.as(world.school, world.motherUser, () -> resolver.child(world.ayesha.uuid()));

            assertThat(link.getStudent().getUuid()).isEqualTo(world.ayesha.uuid());
            assertThat(link.isPortalAccess()).isTrue();
        }

        @Test
        @DisplayName("gets the same 404 for every child they may not see")
        void everyRefusalIsIdentical() {
            List<UUID> refused = List.of(
                    world.cyrus.uuid(),      // another family's child
                    world.bilal.uuid(),      // their own child, access switched off
                    world.dania.uuid(),      // their own child, archived
                    world.zara.uuid(),       // another school's child
                    UUID.randomUUID());      // nobody at all

            List<String> messages = new ArrayList<>();
            for (UUID childId : refused) {
                Throwable thrown = catchThrowable(() ->
                        world.as(world.school, world.motherUser, () -> resolver.child(childId)));
                assertThat(thrown).as(childId.toString()).isExactlyInstanceOf(ResourceNotFoundException.class);
                messages.add(thrown.getMessage().replace(childId.toString(), "{id}"));
            }
            assertThat(messages).as("indistinguishable").containsOnly("Child not found: {id}");
        }

        @Test
        @DisplayName("loses a child on the very next call once access is switched off")
        void accessOffTakesEffectImmediately() {
            StudentRef child = world.fixture.enrolled(world.school, "Toggle", world.school.sectionA());
            world.fixture.alsoGuardianOf(world.school, world.father, child);
            world.fixture.as(world.school, () ->
                    accounts.setPortalAccess(child.uuid(), world.father.uuid(), true));
            assertThat(world.as(world.school, world.fatherUser, () -> resolver.child(child.uuid()))).isNotNull();

            world.fixture.as(world.school, () ->
                    accounts.setPortalAccess(child.uuid(), world.father.uuid(), false));

            assertThatThrownBy(() -> world.as(world.school, world.fatherUser, () -> resolver.child(child.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("is not a student: resolving 'self' finds nobody")
        void parentIsNotAStudent() {
            assertThatThrownBy(() -> world.as(world.school, world.motherUser, () -> resolver.self()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Students
    // =====================================================================

    @Nested
    @DisplayName("a student")
    class Student {

        @Test
        @DisplayName("resolves to themselves and nobody else")
        void self() {
            var self = world.as(world.school, world.ayeshaUser, () -> resolver.self());
            assertThat(self.getUuid()).isEqualTo(world.ayesha.uuid());
        }

        @Test
        @DisplayName("cannot resolve any child, even their own sibling")
        void studentHasNoChildren() {
            assertThat(world.as(world.school, world.ayeshaUser, () -> resolver.children())).isEmpty();
            assertThatThrownBy(() -> world.as(world.school, world.ayeshaUser, () -> resolver.child(world.ayesha.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> world.as(world.school, world.ayeshaUser, () -> resolver.child(world.bilal.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("who has left or been archived resolves to nobody, even with a principal in hand")
        void onlyCurrentStudents() {
            // The loader refuses such a login before it gets here (P3); this
            // proves the resolver would refuse it on its own.
            StudentRef leaver = world.fixture.enrolled(world.school, "Leaver", world.school.sectionA());
            world.fixture.as(world.school, () -> accounts.createStudentAccount(leaver.uuid(),
                    new CreateStudentAccountRequest("leaver+" + UUID.randomUUID().toString().substring(0, 8)
                            + "@world.test", "PortalStart12345")));
            Long leaverUser = TenantContext.runAs(world.school.id(), () -> tx.execute(s ->
                    students.findById(leaver.id()).orElseThrow().getUser().getId()));
            assertThat(world.as(world.school, leaverUser, () -> resolver.self()).getUuid()).isEqualTo(leaver.uuid());

            world.fixture.setStudentStatus(world.school, leaver, "WITHDRAWN");
            assertThatThrownBy(() -> world.as(world.school, leaverUser, () -> resolver.self()))
                    .isInstanceOf(ResourceNotFoundException.class);

            world.fixture.setStudentStatus(world.school, leaver, "ACTIVE");
            world.fixture.archiveStudent(world.school, leaver);
            assertThatThrownBy(() -> world.as(world.school, leaverUser, () -> resolver.self()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("staff resolve to nobody on either side")
        void staffResolveToNobody() {
            Long admin = world.fixture.adminId(world.school);
            assertThat(world.as(world.school, admin, () -> resolver.children())).isEmpty();
            assertThatThrownBy(() -> world.as(world.school, admin, () -> resolver.child(world.ayesha.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> world.as(world.school, admin, () -> resolver.self()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Tenancy and row-level security
    // =====================================================================

    @Nested
    @DisplayName("another school")
    class Tenancy {

        @Test
        @DisplayName("a parent in school B cannot resolve a school A child, even with a link id to aim at")
        void crossTenantParent() {
            assertThatThrownBy(() -> world.as(world.other, world.zaraMotherUser, () -> resolver.child(world.ayesha.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThat(world.as(world.other, world.zaraMotherUser, () ->
                    resolver.children().stream().map(l -> l.getStudent().getUuid()).toList()))
                    .containsExactly(world.zara.uuid());
        }

        @Test
        @DisplayName("the portal query run under school B cannot see school A's link, whoever it names")
        void queryUnderTheWrongTenantFindsNothing() {
            Optional<StudentGuardian> found = TenantContext.runAs(world.other.id(), () -> tx.execute(s ->
                    links.findPortalChild(world.motherUser, world.ayesha.uuid())));
            assertThat(found).isEmpty();

            List<StudentGuardian> none = TenantContext.runAs(world.other.id(), () -> tx.execute(s ->
                    links.findPortalChildren(world.motherUser)));
            assertThat(none).isEmpty();
        }

        @Test
        @DisplayName("row-level security hides school A's links from raw SQL under school B, and under no tenant")
        void rowLevelSecurity() {
            String sql = "SELECT count(*) FROM student_guardian WHERE id = :id";

            Number underOwnSchool = TenantContext.runAs(world.school.id(), () -> tx.execute(s ->
                    (Number) entityManager.createNativeQuery(sql).setParameter("id", world.mother.linkId())
                            .getSingleResult()));
            Number underOtherSchool = TenantContext.runAs(world.other.id(), () -> tx.execute(s ->
                    (Number) entityManager.createNativeQuery(sql).setParameter("id", world.mother.linkId())
                            .getSingleResult()));
            Number underNoTenant = tx.execute(s ->
                    (Number) entityManager.createNativeQuery(sql).setParameter("id", world.mother.linkId())
                            .getSingleResult());

            assertThat(underOwnSchool.longValue()).isEqualTo(1);
            assertThat(underOtherSchool.longValue()).isZero();
            assertThat(underNoTenant.longValue()).isZero();
        }

        @Test
        @DisplayName("raw SQL under school B cannot switch on school A's portal access")
        void rlsBlocksCrossTenantWrites() {
            int updated = TenantContext.runAs(world.other.id(), () -> tx.execute(s ->
                    entityManager.createNativeQuery("UPDATE student_guardian SET portal_access = TRUE WHERE id = :id")
                            .setParameter("id", world.father.linkId())
                            .executeUpdate()));
            assertThat(updated).isZero();
        }
    }
}
