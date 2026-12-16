package com.schoolmanagement.people.hiring;

import com.schoolmanagement.people.staff.Staff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant- and campus-limited by the database (V83). */
public interface HiringLetterRepository extends JpaRepository<HiringLetter, Long> {

    Optional<HiringLetter> findByUuid(UUID uuid);

    List<HiringLetter> findByCandidateOrderByIssuedOnDescIdDesc(Candidate candidate);

    boolean existsByCandidate(Candidate candidate);

    List<HiringLetter> findByStaffOrderByIssuedOnDescIdDesc(Staff staff);
}
