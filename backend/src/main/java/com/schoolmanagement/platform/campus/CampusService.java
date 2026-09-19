package com.schoolmanagement.platform.campus;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.campus.dto.CampusRequest;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Campus management for the caller's school.
 *
 * <p>No method takes a school id, and none checks ownership: the repository is
 * tenant-filtered by Hibernate and the rows are protected by a PostgreSQL
 * policy. A campus belonging to another school is not found, so a foreign id
 * yields 404 rather than 403.
 */
@Service
public class CampusService {

    private final CampusRepository campusRepository;
    private final SchoolRepository schoolRepository;

    public CampusService(CampusRepository campusRepository, SchoolRepository schoolRepository) {
        this.campusRepository = campusRepository;
        this.schoolRepository = schoolRepository;
    }

    @Transactional(readOnly = true)
    public List<CampusResponse> list() {
        return campusRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(Campus::getName))
                .map(CampusResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CampusResponse get(UUID id) {
        return CampusResponse.from(find(id));
    }

    @Transactional
    public CampusResponse create(CampusRequest request) {
        enforcePlanCampusLimit();

        if (campusRepository.findByCode(request.code()).isPresent()) {
            throw DuplicateResourceException.of("Campus", "code", request.code());
        }

        Campus campus = new Campus(request.name(), request.code(), false);
        apply(campus, request);

        // Saved before promoting, so the partial unique index sees a
        // consistent state: the demotion below must already be flushed.
        Campus saved = campusRepository.save(campus);
        if (request.primary()) {
            promoteToPrimary(saved);
        }
        return CampusResponse.from(saved);
    }

    @Transactional
    public CampusResponse update(UUID id, CampusRequest request) {
        Campus campus = find(id);

        campusRepository.findByCode(request.code())
                .filter(other -> !other.getId().equals(campus.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Campus", "code", request.code());
                });

        campus.setName(request.name());
        apply(campus, request);

        if (request.primary() && !campus.isPrimary()) {
            promoteToPrimary(campus);
        }
        return CampusResponse.from(campusRepository.save(campus));
    }

    /**
     * Deactivates a campus.
     *
     * <p>Deliberately not a hard delete: a campus will shortly have students,
     * staff and fee history hanging off it, and removing the row would either
     * cascade that away or fail on a foreign key. The primary campus cannot be
     * deactivated, because a school with no primary campus has no sensible
     * default anywhere.
     */
    @Transactional
    public void deactivate(UUID id) {
        Campus campus = find(id);

        if (campus.isPrimary()) {
            throw new BusinessRuleException(
                    "The primary campus cannot be deactivated. Make another campus primary first.");
        }
        if (!campus.isActive()) {
            return;
        }

        campus.setActive(false);
        campusRepository.save(campus);
    }

    // ---------------------------------------------------------------------

    private Campus find(UUID id) {
        return campusRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", id));
    }

    private void apply(Campus campus, CampusRequest request) {
        campus.setAddress(request.address());
        campus.setCity(request.city());
        campus.setPhone(request.phone());
        campus.setEmail(request.email());
    }

    /**
     * Moves the primary flag.
     *
     * <p>The old primary is demoted and flushed <em>before</em> the new one is
     * promoted. A partial unique index enforces one primary per school, so
     * promoting first would violate it mid-transaction.
     */
    private void promoteToPrimary(Campus campus) {
        campusRepository.findByPrimaryTrue()
                .filter(existing -> !existing.getId().equals(campus.getId()))
                .ifPresent(existing -> {
                    existing.setPrimary(false);
                    campusRepository.saveAndFlush(existing);
                });

        campus.setPrimary(true);
        campusRepository.save(campus);
    }

    /**
     * Refuses to exceed the campus allowance of the school's plan.
     *
     * <p>402 rather than 403: the caller is permitted to do this, their
     * subscription simply does not stretch that far.
     */
    private void enforcePlanCampusLimit() {
        School school = schoolRepository.findById(TenantContext.require())
                .orElseThrow(() -> ResourceNotFoundException.of("School", TenantContext.require()));

        Plan plan = school.getPlan();
        long current = campusRepository.count();

        if (!plan.allowsCampusCount(current + 1)) {
            throw new PlanLimitExceededException(
                    "The %s plan allows %d campus(es). Upgrade to add more."
                            .formatted(plan.getName(), plan.getMaxCampuses()));
        }
    }

    /** 402 Payment Required: a subscription limit, not a permission failure. */
    public static class PlanLimitExceededException extends com.schoolmanagement.common.error.ApiException {
        public PlanLimitExceededException(String message) {
            super(HttpStatus.PAYMENT_REQUIRED,
                    com.schoolmanagement.common.error.ErrorCode.PLAN_LIMIT_EXCEEDED, message);
        }
    }
}
