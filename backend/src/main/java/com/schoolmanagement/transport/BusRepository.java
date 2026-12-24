package com.schoolmanagement.transport;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BusRepository extends JpaRepository<Bus, Long> {

    Optional<Bus> findByUuid(UUID uuid);

    @Query("SELECT b FROM Bus b ORDER BY LOWER(b.busNumber)")
    List<Bus> findAllOrdered();

    @Query("SELECT COUNT(b) FROM Bus b WHERE LOWER(TRIM(b.busNumber)) = LOWER(:number) AND b.id <> :exceptId")
    long countSameNumber(@Param("number") String number, @Param("exceptId") long exceptId);
}
