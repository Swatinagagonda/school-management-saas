package com.schoolmanagement.communication;

import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who each audience reaches once portal accounts exist (portal phase P2).
 *
 * <p>The rule under test: a family member is reached through portal
 * <em>eligibility</em> -- a live link with {@code portal_access}, an active
 * account, the system portal role -- and never merely by holding a portal
 * role. Every "excluded" case below is built so that it is eligible in every
 * respect but the one being tested, so a passing test means that one rule did
 * the excluding.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Audience resolution with portal accounts")
class AudienceResolverTest {

    @Autowired private AudienceResolver resolver;
    @Autowired private RoleRepository roleRepository;
    @Autowired private ApplicationContext context;

    private PortalFixture fixture;
    private SchoolRef school;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Audience");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private AudienceResolver.Audience resolve(NoticeAudience audience) {
        return fixture.as(school, () -> resolver.resolve(audience, null, null));
    }

    /** A child with one guardian who has an account AND portal access: fully eligible. */
    private Long eligibleParentOf(StudentRef child, String name) {
        GuardianRef guardian = fixture.guardianOf(school, child, name);
        Long parent = fixture.parentAccount(school, guardian);
        fixture.grantPortalAccess(school, guardian.linkId());
        return parent;
    }

    // =====================================================================
    // PARENTS
    // =====================================================================

    @Nested
    @DisplayName("PARENTS")
    class Parents {

        @Test
        @DisplayName("reaches guardians with portal access, as portal recipients")
        void reachesEligibleGuardians() {
            Long parent = eligibleParentOf(fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");

            AudienceResolver.Audience audience = resolve(NoticeAudience.PARENTS);

            assertThat(audience.portalUserIds()).containsExactly(parent);
            assertThat(audience.staffUserIds()).isEmpty();
        }

        @Test
        @DisplayName("a guardian account without portal_access is not reached")
        void portalAccessOffExcludes() {
            StudentRef child = fixture.enrolled(school, "Ayesha", school.sectionA());
            GuardianRef guardian = fixture.guardianOf(school, child, "Sana");
            fixture.parentAccount(school, guardian);
            // An account, the PARENT role, an active child -- but the link
            // was never granted portal access.

            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("holding the PARENT role alone reaches nothing")
        void roleAloneIsNotEnough() {
            // A PARENT login linked to no guardian at all. The rule is
            // eligibility, never "everyone who holds the role".
            fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PARENT").orElseThrow());

            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("a linked account without the PARENT role is not reached")
        void linkWithoutRoleExcludes() {
            // The teacher whose parent access was revoked: still an active
            // user because they work here, linked to their child's guardian
            // row, but no longer holding PARENT.
            StudentRef child = fixture.enrolled(school, "Ayesha", school.sectionA());
            GuardianRef guardian = fixture.guardianOf(school, child, "Sana");
            Long teacher = fixture.teacher(school, "Maryam");
            fixture.linkGuardianToAccount(school, guardian, teacher);
            fixture.grantPortalAccess(school, guardian.linkId());

            assertThat(resolve(NoticeAudience.PARENTS).portalUserIds()).doesNotContain(teacher);
        }

        @Test
        @DisplayName("a school-made role coded PARENT does not count")
        void schoolMadeParentRoleDoesNotCount() {
            StudentRef child = fixture.enrolled(school, "Ayesha", school.sectionA());
            GuardianRef guardian = fixture.guardianOf(school, child, "Sana");
            Long impostor = fixture.accountWithRoles(school, fixture.schoolRole(school, "PARENT"));
            fixture.linkGuardianToAccount(school, guardian, impostor);
            fixture.grantPortalAccess(school, guardian.linkId());

            // A label a school typed is not a grant V14 made.
            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("a suspended account is not reached")
        void suspendedAccountExcludes() {
            Long parent = eligibleParentOf(fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            fixture.setUserStatus(school, parent, "SUSPENDED");

            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("guardians of archived children, or archived guardians, are not reached")
        void archivedExcludes() {
            StudentRef archivedChild = fixture.enrolled(school, "Ayesha", school.sectionA());
            eligibleParentOf(archivedChild, "Sana");
            fixture.archiveStudent(school, archivedChild);

            StudentRef child = fixture.enrolled(school, "Bilal", school.sectionA());
            GuardianRef archivedGuardian = fixture.guardianOf(school, child, "Hina");
            fixture.parentAccount(school, archivedGuardian);
            fixture.grantPortalAccess(school, archivedGuardian.linkId());
            fixture.archiveGuardian(school, archivedGuardian);

            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("a family whose children have all left is not addressed as a current parent")
        void formerStudentsFamilyExcludedFromBroadcast() {
            StudentRef graduate = fixture.enrolled(school, "Ayesha", school.sectionA());
            eligibleParentOf(graduate, "Sana");
            fixture.setStudentStatus(school, graduate, "GRADUATED");

            // They can still read the child's records (D7) -- but "school
            // closed tomorrow" is not addressed to them.
            assertThat(resolve(NoticeAudience.PARENTS).isEmpty()).isTrue();
        }

        @Test
        @DisplayName("a parent of two children is reached once")
        void siblingsReachTheParentOnce() {
            StudentRef first = fixture.enrolled(school, "Ayesha", school.sectionA());
            StudentRef second = fixture.enrolled(school, "Bilal", school.sectionB());
            GuardianRef guardian = fixture.guardianOf(school, first, "Sana");
            Long secondLink = fixture.alsoGuardianOf(school, guardian, second);
            Long parent = fixture.parentAccount(school, guardian);
            fixture.grantPortalAccess(school, guardian.linkId());
            fixture.grantPortalAccess(school, secondLink);

            assertThat(resolve(NoticeAudience.PARENTS).userIds()).containsExactly(parent);
        }
    }

    // =====================================================================
    // STUDENTS, CLASS, SECTION
    // =====================================================================

    @Nested
    @DisplayName("STUDENTS, CLASS and SECTION")
    class FamiliesOfAGroup {

        @Test
        @DisplayName("STUDENTS reaches active student accounts only")
        void studentsAudience() {
            StudentRef current = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long currentAccount = fixture.studentAccount(school, current);
            StudentRef left = fixture.enrolled(school, "Bilal", school.sectionA());
            fixture.studentAccount(school, left);
            fixture.setStudentStatus(school, left, "WITHDRAWN");

            assertThat(resolve(NoticeAudience.STUDENTS).portalUserIds()).containsExactly(currentAccount);
        }

        @Test
        @DisplayName("SECTION reaches that section's families and no other section's")
        void sectionAudience() {
            StudentRef inA = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long parentA = eligibleParentOf(inA, "Sana");
            Long studentA = fixture.studentAccount(school, inA);
            StudentRef inB = fixture.enrolled(school, "Bilal", school.sectionB());
            Long parentB = eligibleParentOf(inB, "Hina");

            AudienceResolver.Audience audience = fixture.as(school, () -> resolver.resolve(
                    NoticeAudience.SECTION, null, sectionId(school.sectionA().id())));

            assertThat(audience.portalUserIds()).containsExactlyInAnyOrder(parentA, studentA);
            assertThat(audience.portalUserIds()).doesNotContain(parentB);
        }

        @Test
        @DisplayName("CLASS reaches every section's families, and excludes portal_access=false")
        void classAudience() {
            Long parentA = eligibleParentOf(fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            Long parentB = eligibleParentOf(fixture.enrolled(school, "Bilal", school.sectionB()), "Hina");

            StudentRef noAccess = fixture.enrolled(school, "Cyrus", school.sectionA());
            GuardianRef withoutAccess = fixture.guardianOf(school, noAccess, "Nida");
            Long lockedOut = fixture.parentAccount(school, withoutAccess);

            AudienceResolver.Audience audience = fixture.as(school, () -> resolver.resolve(
                    NoticeAudience.CLASS, classId(school.grade().id()), null));

            assertThat(audience.portalUserIds()).containsExactlyInAnyOrder(parentA, parentB);
            assertThat(audience.portalUserIds()).doesNotContain(lockedOut);
        }
    }

    // =====================================================================
    // Staff audiences, ALL (D5), and the staff/portal split
    // =====================================================================

    @Nested
    @DisplayName("STAFF, TEACHERS and ALL")
    class StaffAndEveryone {

        @Test
        @DisplayName("STAFF and TEACHERS never include portal accounts")
        void staffAudiencesExcludePortal() {
            Long teacher = fixture.teacher(school, "Maryam");
            Long parent = eligibleParentOf(fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            Long student = fixture.studentAccount(school, fixture.enrolled(school, "Bilal", school.sectionA()));

            for (NoticeAudience audience : List.of(NoticeAudience.STAFF, NoticeAudience.TEACHERS)) {
                AudienceResolver.Audience resolved = resolve(audience);
                assertThat(resolved.staffUserIds()).as("%s", audience).containsExactly(teacher);
                assertThat(resolved.userIds()).as("%s", audience).doesNotContain(parent, student);
            }
        }

        @Test
        @DisplayName("D5: ALL reaches staff and eligible portal users, each on their own side")
        void allReachesStaffAndEligiblePortalUsers() {
            Long teacher = fixture.teacher(school, "Maryam");
            Long parent = eligibleParentOf(fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            Long student = fixture.studentAccount(school, fixture.enrolled(school, "Bilal", school.sectionA()));

            AudienceResolver.Audience all = resolve(NoticeAudience.ALL);

            assertThat(all.staffUserIds()).contains(teacher);
            assertThat(all.portalUserIds()).containsExactlyInAnyOrder(parent, student);
        }

        @Test
        @DisplayName("D5: a portal login with no enabled link is not reached by ALL")
        void allExcludesIneligiblePortalLogins() {
            // A PARENT account whose guardian link was never granted access.
            GuardianRef guardian = fixture.guardianOf(school,
                    fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            Long ineligible = fixture.parentAccount(school, guardian);

            assertThat(resolve(NoticeAudience.ALL).userIds()).doesNotContain(ineligible);
        }

        @Test
        @DisplayName("a teacher who is also an eligible parent is reached once by ALL, as staff")
        void teacherParentIsStaffOnce() {
            StudentRef child = fixture.enrolled(school, "Ayesha", school.sectionA());
            GuardianRef guardian = fixture.guardianOf(school, child, "Maryam");
            Long teacher = fixture.teacher(school, "Maryam");
            fixture.addSystemRole(school, teacher, "PARENT");
            fixture.linkGuardianToAccount(school, guardian, teacher);
            fixture.grantPortalAccess(school, guardian.linkId());

            AudienceResolver.Audience all = resolve(NoticeAudience.ALL);

            // Staff screens are open to them, so the staff link is the one
            // they get; and one notice is one notification.
            assertThat(all.staffUserIds()).contains(teacher);
            assertThat(all.portalUserIds()).doesNotContain(teacher);
            assertThat(all.userIds().stream().filter(teacher::equals).count()).isEqualTo(1);
        }
    }

    // =====================================================================
    // Targeted resolution and tenancy
    // =====================================================================

    @Nested
    @DisplayName("Targeted resolution")
    class Targeted {

        @Test
        @DisplayName("guardiansOf reaches that child's family and no other")
        void guardiansOfIsTargeted() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long ayeshasParent = eligibleParentOf(ayesha, "Sana");
            Long otherParent = eligibleParentOf(fixture.enrolled(school, "Bilal", school.sectionA()), "Hina");

            AudienceResolver.Audience audience =
                    fixture.as(school, () -> resolver.guardiansOf(List.of(ayesha.id())));

            assertThat(audience.portalUserIds()).containsExactly(ayeshasParent);
            assertThat(audience.userIds()).doesNotContain(otherParent);
        }

        @Test
        @DisplayName("guardiansOf never reaches the student themselves")
        void guardiansOfExcludesTheStudent() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long studentAccount = fixture.studentAccount(school, ayesha);

            assertThat(fixture.as(school, () -> resolver.guardiansOf(List.of(ayesha.id()))).userIds())
                    .doesNotContain(studentAccount);
        }

        @Test
        @DisplayName("another school's family is never reached, even by naming its student")
        void crossTenantIsImpossible() {
            SchoolRef other = fixture.school("Other");
            StudentRef theirs = fixture.enrolled(other, "Zara", other.sectionA());
            GuardianRef theirGuardian = fixture.guardianOf(other, theirs, "Rabia");
            Long theirParent = fixture.parentAccount(other, theirGuardian);
            fixture.grantPortalAccess(other, theirGuardian.linkId());

            // Resolving as THIS school, naming the other school's student id.
            AudienceResolver.Audience targeted =
                    fixture.as(school, () -> resolver.guardiansOf(List.of(theirs.id())));
            AudienceResolver.Audience parents = resolve(NoticeAudience.PARENTS);
            AudienceResolver.Audience all = resolve(NoticeAudience.ALL);

            assertThat(targeted.userIds()).doesNotContain(theirParent);
            assertThat(parents.userIds()).doesNotContain(theirParent);
            assertThat(all.userIds()).doesNotContain(theirParent);
        }
    }

    // =====================================================================
    // Helpers: notice targets are stored by database id
    // =====================================================================

    private Long classId(java.util.UUID uuid) {
        return fixture.as(school, () -> context.getBean(
                com.schoolmanagement.academics.AcademicStructureService.class).findClass(uuid).getId());
    }

    private Long sectionId(java.util.UUID uuid) {
        return fixture.as(school, () -> context.getBean(
                com.schoolmanagement.academics.AcademicStructureService.class).findSection(uuid).getId());
    }
}
