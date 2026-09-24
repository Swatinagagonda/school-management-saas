package com.schoolmanagement.communication;

import com.schoolmanagement.iam.user.User;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * The queries that turn an audience into user ids.
 *
 * <p>Extends the bare {@link Repository} marker rather than
 * {@code JpaRepository}: this is a read-only lookup for {@link AudienceResolver}
 * and nothing should be able to save a {@code User} through it.
 *
 * <p>Every method returns ids, not entities. A fan-out to four hundred people
 * needs four hundred numbers; loading four hundred {@code User} objects with
 * their roles and permissions to read one field off each would be the most
 * expensive way imaginable to do nothing.
 *
 * <p><strong>{@code schoolId} is passed explicitly</strong> on every query
 * that reaches {@code User}. {@code User} extends {@code BaseEntity}, not
 * {@code TenantAware} -- platform operators belong to no school, so the column
 * is nullable and {@code @TenantId} cannot apply. Staff, guardians, students,
 * enrolments and exams are tenant-aware, so Hibernate filters them and
 * PostgreSQL row-level security polices them independently; the explicit
 * {@code u.schoolId} is what closes the one gap those two leave.
 *
 * <h2>Who counts as a portal recipient</h2>
 *
 * <p>Three conditions, all required, in every portal query below:
 *
 * <ul>
 *   <li><strong>A live link.</strong> A parent is reached through a
 *       {@code student_guardian} row with {@code portal_access = true}; being
 *       linked to a child is not the same as being allowed to hear about them.
 *       Archived guardians and archived students never qualify.</li>
 *   <li><strong>An active account.</strong> A suspended login hears
 *       nothing.</li>
 *   <li><strong>The system portal role.</strong> Not merely a linked
 *       {@code user_id}: a teacher whose parent access was revoked is still
 *       an active user -- they work here -- so without this they would go on
 *       receiving their child's alerts. And the <em>system</em> role, because
 *       a school may create its own role coded {@code PARENT}, and a label a
 *       school typed is not a grant V14 made.</li>
 * </ul>
 */
public interface AudienceRepository extends Repository<User, Long> {

    /**
     * Every account that works here or otherwise isn't portal-only.
     *
     * <p>The staff half of {@code ALL}. An account holding at least one role
     * that is not a system portal role -- or holding no role at all -- is
     * exactly the set {@code ALL} reached before the portal existed, so
     * existing recipients are unchanged. What is excluded is the account
     * whose only roles are portal roles: those reach {@code ALL} through the
     * eligibility queries instead, so a portal login with no enabled link is
     * told nothing merely because it exists.
     */
    @Query("SELECT u.id FROM User u "
            + "WHERE u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE "
            + "AND (EXISTS (SELECT r.id FROM User x JOIN x.roles r WHERE x.id = u.id "
            + "            AND (r.schoolId IS NOT NULL OR r.code NOT IN :portalRoles)) "
            + "     OR NOT EXISTS (SELECT r.id FROM User x JOIN x.roles r WHERE x.id = u.id))")
    List<Long> findActiveNonPortalUserIds(@Param("schoolId") Long schoolId,
                                          @Param("portalRoles") Collection<String> portalRoles);

    /**
     * Accounts holding a named role.
     *
     * <p>Matches on the role code rather than on {@code staff.staff_type}
     * because the role is what actually governs what a person may do. Someone
     * who holds TEACHER is treated as a teacher everywhere else in this
     * codebase, and an audience that disagreed with authorisation would be a
     * bug waiting to be reported as one.
     */
    @Query("SELECT DISTINCT u.id FROM User u JOIN u.roles r "
            + "WHERE u.schoolId = :schoolId AND r.code = :roleCode "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE")
    List<Long> findActiveUserIdsWithRole(@Param("schoolId") Long schoolId,
                                         @Param("roleCode") String roleCode);

    /**
     * Accounts attached to an active staff record.
     *
     * <p>Narrower than "every account": the administrator created when a
     * school registers has no staff row, and a notice addressed to staff is
     * about the people who work here.
     */
    @Query("SELECT s.user.id FROM Staff s WHERE s.user IS NOT NULL "
            + "AND s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.staff.StaffStatus.ACTIVE")
    List<Long> findActiveStaffUserIds();

    // =====================================================================
    // Portal: parents
    // =====================================================================

    /**
     * {@code PARENTS}: guardians with portal access to a child currently at
     * the school.
     *
     * <p>ACTIVE only, unlike {@link #findGuardianUserIdsOf}. A family whose
     * children have all graduated can still read those records, but "school
     * closed tomorrow" is not addressed to them.
     */
    @Query("SELECT DISTINCT u.id FROM StudentGuardian sg "
            + "JOIN sg.guardian g JOIN g.user u JOIN sg.student s JOIN u.roles r "
            + "WHERE sg.portalAccess = TRUE "
            + "AND g.deletedAt IS NULL AND s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE "
            + "AND u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE "
            + "AND r.code = :parentRole AND r.schoolId IS NULL")
    List<Long> findPortalParentUserIds(@Param("schoolId") Long schoolId,
                                       @Param("parentRole") String parentRole);

    /**
     * The guardians of particular students who may see them in the portal.
     *
     * <p>The targeted query every event uses: an absence concerns one child's
     * family, never the school's. Any status but archived, because a
     * withdrawn child's family still has read-only access to their records
     * (D7) and a final invoice or result is about exactly that child.
     */
    @Query("SELECT DISTINCT u.id FROM StudentGuardian sg "
            + "JOIN sg.guardian g JOIN g.user u JOIN sg.student s JOIN u.roles r "
            + "WHERE s.id IN :studentIds "
            + "AND sg.portalAccess = TRUE "
            + "AND g.deletedAt IS NULL AND s.deletedAt IS NULL "
            + "AND u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE "
            + "AND r.code = :parentRole AND r.schoolId IS NULL")
    List<Long> findGuardianUserIdsOf(@Param("schoolId") Long schoolId,
                                     @Param("studentIds") Collection<Long> studentIds,
                                     @Param("parentRole") String parentRole);

    // =====================================================================
    // Portal: students
    // =====================================================================

    /** {@code STUDENTS}: accounts of students currently at the school. */
    @Query("SELECT DISTINCT u.id FROM Student s JOIN s.user u JOIN u.roles r "
            + "WHERE s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE "
            + "AND u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE "
            + "AND r.code = :studentRole AND r.schoolId IS NULL")
    List<Long> findPortalStudentUserIds(@Param("schoolId") Long schoolId,
                                        @Param("studentRole") String studentRole);

    /**
     * The accounts of particular students.
     *
     * <p>ACTIVE only: a student's own login works only while they are at the
     * school, so it is told about nothing once they have left.
     */
    @Query("SELECT DISTINCT u.id FROM Student s JOIN s.user u JOIN u.roles r "
            + "WHERE s.id IN :studentIds "
            + "AND s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE "
            + "AND u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE "
            + "AND r.code = :studentRole AND r.schoolId IS NULL")
    List<Long> findStudentUserIdsOf(@Param("schoolId") Long schoolId,
                                    @Param("studentIds") Collection<Long> studentIds,
                                    @Param("studentRole") String studentRole);

    // =====================================================================
    // Who is in a class, a section, or an exam
    // =====================================================================

    @Query("SELECT DISTINCT e.student.id FROM Enrollment e "
            + "WHERE e.session.id = :sessionId AND e.schoolClass.id = :classId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    List<Long> findStudentIdsEnrolledInClass(@Param("sessionId") Long sessionId,
                                             @Param("classId") Long classId);

    @Query("SELECT DISTINCT e.student.id FROM Enrollment e "
            + "WHERE e.session.id = :sessionId AND e.section.id = :sectionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    List<Long> findStudentIdsEnrolledInSection(@Param("sessionId") Long sessionId,
                                               @Param("sectionId") Long sectionId);

    /**
     * Students in any class that sat the exam, in the exam's own session.
     *
     * <p>The exam's session rather than the current one, so publishing last
     * term's results after the year has rolled over still reaches the pupils
     * who sat them rather than whoever is in those classes now.
     */
    @Query("SELECT DISTINCT e.student.id FROM Enrollment e, Exam x "
            + "WHERE x.id = :examId AND e.session.id = x.session.id "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "AND e.schoolClass.id IN "
            + "    (SELECT es.schoolClass.id FROM ExamSchedule es WHERE es.exam.id = :examId)")
    List<Long> findStudentIdsSittingExam(@Param("examId") Long examId);
}
