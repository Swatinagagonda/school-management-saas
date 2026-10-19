package com.schoolmanagement.marketing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Data access for {@link DemoRequest}.
 *
 * <p>No finder by email or phone, deliberately. Nothing in the product looks
 * a sender up by either, and the method would be the first step towards it.
 */
public interface DemoRequestRepository extends JpaRepository<DemoRequest, Long> {

    boolean existsByUuid(UUID uuid);
}
