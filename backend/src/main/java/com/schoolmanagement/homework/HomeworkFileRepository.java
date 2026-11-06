package com.schoolmanagement.homework;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomeworkFileRepository extends JpaRepository<HomeworkFile, Long> {

    Optional<HomeworkFile> findByUuid(UUID uuid);

    @Query("SELECT f FROM HomeworkFile f WHERE f.homework.id IN :homeworkIds ORDER BY f.id")
    List<HomeworkFile> findForHomework(@Param("homeworkIds") Collection<Long> homeworkIds);

    long countByHomeworkId(Long homeworkId);
}
