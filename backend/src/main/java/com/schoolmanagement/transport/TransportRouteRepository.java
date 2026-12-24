package com.schoolmanagement.transport;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportRouteRepository extends JpaRepository<TransportRoute, Long> {

    Optional<TransportRoute> findByUuid(UUID uuid);

    @Query("SELECT r FROM TransportRoute r ORDER BY LOWER(r.name)")
    List<TransportRoute> findAllOrdered();

    @Query("SELECT COUNT(r) FROM TransportRoute r WHERE LOWER(TRIM(r.name)) = LOWER(:name) AND r.id <> :exceptId")
    long countSameName(@Param("name") String name, @Param("exceptId") long exceptId);

    long countByBus(Bus bus);
}
