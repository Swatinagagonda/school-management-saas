package com.schoolmanagement.iam.user;

import com.schoolmanagement.iam.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
     * Finds any user with this email, regardless of school.
     *
     * <p>Used by login, where the school is not yet known. It is deliberately
     * NOT exposed through an endpoint: it would let a caller probe which
     * emails exist across the whole platform.
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findAnyByEmail(@Param("email") String email);

    Optional<User> findByUuid(UUID uuid);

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
