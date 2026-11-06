package com.schoolmanagement.people.document;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StaffDocumentRepository extends JpaRepository<StaffDocument, Long> {

    @Query("SELECT d FROM StaffDocument d JOIN FETCH d.documentType WHERE d.staff.id = :staffId")
    List<StaffDocument> findForStaff(@Param("staffId") Long staffId);

    Optional<StaffDocument> findByStaffIdAndDocumentTypeId(Long staffId, Long documentTypeId);

    boolean existsByDocumentTypeId(Long documentTypeId);
}
