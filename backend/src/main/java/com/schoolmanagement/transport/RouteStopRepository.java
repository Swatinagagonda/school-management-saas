package com.schoolmanagement.transport;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    Optional<RouteStop> findByUuid(UUID uuid);

    List<RouteStop> findByRouteOrderByPositionAsc(TransportRoute route);
}
