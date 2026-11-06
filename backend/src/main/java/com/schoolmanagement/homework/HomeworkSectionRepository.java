package com.schoolmanagement.homework;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface HomeworkSectionRepository extends JpaRepository<HomeworkSection, Long> {

    @Query("SELECT s FROM HomeworkSection s JOIN FETCH s.section WHERE s.homework.id IN :homeworkIds")
    List<HomeworkSection> findForHomework(@Param("homeworkIds") Collection<Long> homeworkIds);

    boolean existsByHomeworkIdAndSectionId(Long homeworkId, Long sectionId);
}
