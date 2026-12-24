package com.schoolmanagement.people.hiring;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HiringQuestionRepository extends JpaRepository<HiringQuestion, Long> {

    Optional<HiringQuestion> findByUuid(UUID uuid);

    @Query("SELECT q FROM HiringQuestion q WHERE LOWER(q.post) = LOWER(:post) ORDER BY q.id")
    List<HiringQuestion> findByPost(@Param("post") String post);

    @Query("SELECT COUNT(q) FROM HiringQuestion q WHERE LOWER(q.post) = LOWER(:post)")
    long countByPost(@Param("post") String post);

    /** The same words for this post, ignoring capitals and extra spaces (as the unique index in V87). */
    @Query(value = "SELECT COUNT(*) FROM hiring_questions WHERE lower(regexp_replace(btrim(post), '\\s+', ' ', 'g')) = lower(:post)"
            + " AND lower(regexp_replace(btrim(question), '\\s+', ' ', 'g')) = lower(:question) AND id <> :exceptId",
            nativeQuery = true)
    long countSame(@Param("post") String post, @Param("question") String question, @Param("exceptId") long exceptId);

    /** The posts candidates applied for (within this person's campus). */
    @Query("SELECT DISTINCT c.appliedFor FROM Candidate c")
    List<String> candidatePosts();

    /** Each post with questions, and how many. */
    @Query("SELECT q.post, COUNT(q) FROM HiringQuestion q GROUP BY q.post")
    List<Object[]> countPerPost();

    /**
     * Holds this post's lock until the transaction ends, so two people adding at once can't pass 300 together. A hash
     * collision only makes two posts wait for each other.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended('hiring_questions:' || :post, :schoolId))) held",
            nativeQuery = true)
    Integer lockPost(@Param("schoolId") long schoolId, @Param("post") String post);
}
