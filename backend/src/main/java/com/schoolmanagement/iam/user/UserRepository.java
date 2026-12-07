package com.schoolmanagement.iam.user;

import com.schoolmanagement.iam.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Looks up a platform operator (no school) by email.
     *
     * <p>Separate from the school-scoped lookup because the two are genuinely
     * different queries: NULL does not compare equal to anything in SQL, so
     * "WHERE school_id = NULL" would never match.
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email) AND u.schoolId IS NULL")
    Optional<User> findPlatformUserByEmail(@Param("email") String email);

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email) AND u.schoolId = :schoolId")
    Optional<User> findByEmailAndSchoolId(@Param("email") String email, @Param("schoolId") Long schoolId);

    /**
     * Every user with this email, across all schools.
     *
     * <p>Returns a LIST, not an Optional. Email is unique per school, not
     * globally -- the same person may legitimately hold an account at two
     * schools -- so an Optional here throws NonUniqueResultException and turns
     * a legitimate login into a 500 for both people.
     *
     * <p>Login is given an email and nothing else, so it disambiguates by
     * testing the credential against each candidate. The proper fix is to
     * scope login by subdomain, which is planned for Phase 16.
     *
     * <p>Deliberately NOT exposed through an endpoint: it would let a caller
     * probe which emails exist across the whole platform.
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    List<User> findAllByEmail(@Param("email") String email);

    /**
     * Every login whose sign-in phone ends in these ten digits, in any
     * school: phone sign-in, like email sign-in, starts before a school is
     * known. Never exposed through an endpoint; the caller decides which of
     * them may sign in this way.
     */
    @Query(value = "SELECT * FROM users WHERE sign_in_phone_key = :key", nativeQuery = true)
    List<User> findAllBySignInPhoneKey(@Param("key") String key);

    Optional<User> findByUuid(UUID uuid);

    /** A school's accounts holding one role, active or not (the Super Admin's principal list, 2026-12-07). */
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT u FROM User u JOIN u.roles r "
            + "WHERE u.schoolId = :schoolId AND r.code = :roleCode ORDER BY u.firstName")
    java.util.List<User> findBySchoolIdAndRoleCode(@org.springframework.data.repository.query.Param("schoolId") Long schoolId,
                                                   @org.springframework.data.repository.query.Param("roleCode") String roleCode);

    /** The school's admin accounts (the system School admin role), by name: for the principal's Admin access page. */
    @Query("SELECT DISTINCT u FROM User u JOIN u.roles r WHERE u.schoolId = :schoolId "
            + "AND r.schoolId IS NULL AND r.code = 'SCHOOL_ADMIN' ORDER BY u.firstName, u.lastName, u.id")
    List<User> findSchoolAdmins(@Param("schoolId") Long schoolId);

    /**
     * Loads a user with roles AND the permissions of those roles in one query.
     *
     * <p>Called on every authenticated request. Without the fetch joins this
     * would be three round trips per request (user, then roles, then
     * permissions per role) -- the classic N+1 problem, on the hottest path in
     * the application.
     *
     * <p>DISTINCT is required because joining two collections multiplies rows.
     */
    @Query("SELECT DISTINCT u FROM User u "
            + "LEFT JOIN FETCH u.roles r "
            + "LEFT JOIN FETCH r.permissions "
            + "WHERE u.id = :id")
    Optional<User> findByIdWithRolesAndPermissions(@Param("id") Long id);

    @Query("SELECT COUNT(u) FROM User u WHERE u.schoolId IS NULL")
    long countPlatformUsers();

    /**
     * Active user count for one school.
     *
     * <p>Counts in the database rather than loading users and counting in
     * Java: the difference is one integer over the wire versus every user row.
     */
    @Query("SELECT COUNT(u) FROM User u WHERE u.schoolId = :schoolId AND u.status = "
            + "com.schoolmanagement.iam.user.UserStatus.ACTIVE")
    long countActiveBySchoolId(@Param("schoolId") Long schoolId);
}
