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
     * Parents already on file who might be the one being entered: same phone
     * (last ten digits) or same ID number (letters and digits only).
     *
     * <p>Native SQL because the comparison is on normalised text, and the
     * expressions here are exactly the ones V16 indexed. A native query is not
     * seen by Hibernate's tenant filter, so the school is named explicitly --
     * and row-level security applies to it regardless.
     *
     * @param phoneKey  digits-only phone, last ten; null to skip
     * @param idKey     upper-case alphanumeric ID; null to skip
     */
    @Query(value = """
            SELECT * FROM guardians
            WHERE school_id = :schoolId
              AND deleted_at IS NULL
              AND ((CAST(:phoneKey AS TEXT) IS NOT NULL
                    AND right(regexp_replace(phone, '[^0-9]', '', 'g'), 10) = :phoneKey)
                OR (CAST(:idKey AS TEXT) IS NOT NULL AND national_id IS NOT NULL
                    AND upper(regexp_replace(national_id, '[^A-Za-z0-9]', '', 'g')) = :idKey))
            ORDER BY first_name, last_name, id
            LIMIT 10
            """, nativeQuery = true)
    List<Guardian> findMatches(@Param("schoolId") Long schoolId,
                               @Param("phoneKey") String phoneKey,
                               @Param("idKey") String idKey);

    List<Guardian> findAllByDeletedAtIsNull();

    /** Whether this account is already some guardian's portal login. */
    boolean existsByUserId(Long userId);
}
