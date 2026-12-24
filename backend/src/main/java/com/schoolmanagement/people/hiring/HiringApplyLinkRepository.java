package com.schoolmanagement.people.hiring;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HiringApplyLinkRepository extends JpaRepository<HiringApplyLink, Long> {

    /** The current school's link (one per school; the school wall keeps it to this school). */
    Optional<HiringApplyLink> findFirstByOrderByIdAsc();
}
