package com.schoolmanagement.communication;

import com.schoolmanagement.iam.user.User;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * The three queries that turn an audience into user ids.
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
 * <p><strong>{@code schoolId} is passed explicitly</strong> on the user
 * queries. {@code User} extends {@code BaseEntity}, not {@code TenantAware} --
 * platform operators belong to no school, so the column is nullable and
 * {@code @TenantId} cannot apply. The Staff query needs no such parameter
 * because {@code Staff} is tenant-aware and Hibernate filters it.
 */
public interface AudienceRepository extends Repository<User, Long> {

    /** Every account that can currently log in to this school. */
    @Query("SELECT u.id FROM User u WHERE u.schoolId = :schoolId "
            + "AND u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE")
    List<Long> findActiveUserIds(@Param("schoolId") Long schoolId);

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
}
