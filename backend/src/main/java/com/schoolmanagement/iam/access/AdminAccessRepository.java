package com.schoolmanagement.iam.access;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AdminAccessRepository extends JpaRepository<AdminAccess, Long> {

    /** Its own read transaction, so row-level security sees the current school outside a service transaction. */
    @Transactional(readOnly = true)
    Optional<AdminAccess> findByUserId(Long userId);

    @Transactional(readOnly = true)
    List<AdminAccess> findByUserIdIn(Collection<Long> userIds);
}
