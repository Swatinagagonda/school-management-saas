package com.schoolmanagement.people.hiring;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewRoundRepository extends JpaRepository<InterviewRound, Long> {

    Optional<InterviewRound> findByUuid(UUID uuid);

    List<InterviewRound> findByCandidateOrderByHeldOnAscIdAsc(Candidate candidate);
}
