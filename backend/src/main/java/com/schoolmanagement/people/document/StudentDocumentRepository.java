package com.schoolmanagement.people.document;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentDocumentRepository extends JpaRepository<StudentDocument, Long> {

    @Query("SELECT d FROM StudentDocument d JOIN FETCH d.documentType WHERE d.student.id = :studentId")
    List<StudentDocument> findForStudent(@Param("studentId") Long studentId);

    Optional<StudentDocument> findByStudentIdAndDocumentTypeId(Long studentId, Long documentTypeId);

    boolean existsByDocumentTypeId(Long documentTypeId);
}
