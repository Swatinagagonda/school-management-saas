package com.schoolmanagement.people.guardian;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GuardianRepository extends JpaRepository<Guardian, Long> {

    Optional<Guardian> findByUuid(UUID uuid);

    Optional<Guardian> findByUuidAndDeletedAtIsNull(UUID uuid);

    /**
     * Parents already on file who might be the one being entered: same phone,
     * compared on its last ten digits.
     *
     * <p>Native SQL because the comparison is on normalised text, and the
     * expressions here are exactly the ones V16 indexed. A native query is not
     * seen by Hibernate's tenant filter, so the school is named explicitly --
     * and row-level security applies to it regardless.
     *
     * @param phoneKey  digits-only phone, last ten
     */
    @Query(value = """
            SELECT * FROM guardians
            WHERE school_id = :schoolId
              AND deleted_at IS NULL
              AND right(regexp_replace(phone, '[^0-9]', '', 'g'), 10) = :phoneKey
            ORDER BY first_name, last_name, id
            LIMIT 10
            """, nativeQuery = true)
    List<Guardian> findMatches(@Param("schoolId") Long schoolId,
                               @Param("phoneKey") String phoneKey);

    List<Guardian> findAllByDeletedAtIsNull();

    /** Whether this account is already some guardian's portal login. */
    boolean existsByUserId(Long userId);
}
