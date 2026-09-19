package com.schoolmanagement.platform.plan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Data access for {@link Plan}.
 *
 * <p>Spring Data derives the query from the method name, so
 * findByCode becomes "where code = ?". No implementation class is written
 * by hand; Spring generates one at startup.
 *
 * <p>Repositories return entities and are called only from services. A
 * controller never touches this interface.
 */
public interface PlanRepository extends JpaRepository<Plan, Long> {

    Optional<Plan> findByCode(String code);

    List<Plan> findAllByActiveTrueOrderByDisplayOrderAsc();

    boolean existsByCode(String code);
}
