package com.schoolmanagement.people.idcard;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface CardDesignDefaultRepository extends JpaRepository<CardDesignDefault, Long> {

    @Transactional(readOnly = true)
    Optional<CardDesignDefault> findByKind(BuiltInDesigns.Kind kind);
}
