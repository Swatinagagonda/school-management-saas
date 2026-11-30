package com.schoolmanagement.people.idcard;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedCardDesignRepository extends JpaRepository<SavedCardDesign, Long> {

    @Transactional(readOnly = true)
    List<SavedCardDesign> findByKindOrderByIdAsc(BuiltInDesigns.Kind kind);

    @Transactional(readOnly = true)
    Optional<SavedCardDesign> findByUuid(UUID uuid);
}
