package com.schoolmanagement.people.hiring;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HiringQuestionPaperRepository extends JpaRepository<HiringQuestionPaper, Long> {

    Optional<HiringQuestionPaper> findByUuid(UUID uuid);

    @Query("SELECT p FROM HiringQuestionPaper p WHERE LOWER(p.post) = LOWER(:post) ORDER BY p.createdAt DESC, p.id DESC")
    List<HiringQuestionPaper> findByPost(@Param("post") String post);

    @Query("SELECT COUNT(p) FROM HiringQuestionPaper p WHERE LOWER(p.post) = LOWER(:post)")
    long countByPost(@Param("post") String post);
}
