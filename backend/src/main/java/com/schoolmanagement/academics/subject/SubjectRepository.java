package com.schoolmanagement.academics.subject;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubjectRepository extends JpaRepository<Subject, Long> {

    Optional<Subject> findByUuid(UUID uuid);

    Optional<Subject> findByCodeAndDeletedAtIsNull(String code);

    List<Subject> findAllByDeletedAtIsNullOrderByNameAsc();

    long countByDeletedAtIsNull();
}
