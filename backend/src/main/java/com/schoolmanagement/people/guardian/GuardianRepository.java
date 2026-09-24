package com.schoolmanagement.people.guardian;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GuardianRepository extends JpaRepository<Guardian, Long> {

    Optional<Guardian> findByUuid(UUID uuid);

    /**
     * Finds an existing guardian by phone.
     *
     * <p>Used to reuse a parent already on file when a sibling is admitted,
     * rather than creating a duplicate that would split the family fee report.
     */
    Optional<Guardian> findByPhoneAndDeletedAtIsNull(String phone);

    List<Guardian> findAllByDeletedAtIsNull();

    /** Whether this account is already some guardian's portal login. */
    boolean existsByUserId(Long userId);
}
