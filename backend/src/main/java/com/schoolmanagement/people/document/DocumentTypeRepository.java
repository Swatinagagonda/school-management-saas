package com.schoolmanagement.people.document;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentTypeRepository extends JpaRepository<DocumentType, Long> {

    Optional<DocumentType> findByUuid(UUID uuid);

    List<DocumentType> findByAudienceAndArchivedFalseOrderByDisplayOrderAscIdAsc(DocumentAudience audience);
}
