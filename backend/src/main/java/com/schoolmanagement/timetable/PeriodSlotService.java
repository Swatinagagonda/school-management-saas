package com.schoolmanagement.timetable;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.timetable.dto.PeriodSlotRequest;
import com.schoolmanagement.timetable.dto.PeriodSlotResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The bell schedule (TTB-1).
 *
 * <p>Separate from {@link TimetableService} because the two change for
 * different reasons and at different rates. A school sets its bell times once
 * a year; it edits the grid weekly. Keeping them apart also keeps the rule
 * that binds them -- you cannot delete a period that lessons are scheduled in
 * -- in one obvious place.
 */
@Service
public class PeriodSlotService {

    private static final Logger log = LoggerFactory.getLogger(PeriodSlotService.class);

    private final PeriodSlotRepository slots;
    private final TimetableEntryRepository entries;
    private final CampusRepository campuses;

    public PeriodSlotService(PeriodSlotRepository slots,
                             TimetableEntryRepository entries,
                             CampusRepository campuses) {
        this.slots = slots;
        this.entries = entries;
        this.campuses = campuses;
    }

    @Transactional(readOnly = true)
    public List<PeriodSlotResponse> list() {
        return slots.findSchedule().stream().map(this::toResponse).toList();
    }

    @Transactional
    public PeriodSlotResponse create(PeriodSlotRequest request) {
        PeriodSlot slot = new PeriodSlot(
                request.periodNumber(), request.startTime(), request.endTime());
        apply(slot, request);

        rejectOverlap(slot, null);

        try {
            PeriodSlot saved = slots.saveAndFlush(slot);
            log.info("Created period slot {} ({})", saved.getId(), saved.displayName());
            return toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            // uq_period_slots_campus / uq_period_slots_schoolwide.
            throw DuplicateResourceException.of(
                    "Period", "number", request.periodNumber());
        }
    }

    @Transactional
    public PeriodSlotResponse update(UUID id, PeriodSlotRequest request) {
        PeriodSlot slot = find(id);
        apply(slot, request);
        slot.setPeriodNumber(request.periodNumber());
        slot.setStartTime(request.startTime());
        slot.setEndTime(request.endTime());

        rejectOverlap(slot, slot.getId());

        try {
            return toResponse(slots.saveAndFlush(slot));
        } catch (DataIntegrityViolationException exception) {
            throw DuplicateResourceException.of("Period", "number", request.periodNumber());
        }
    }

    /**
     * Removes a slot from the bell schedule.
     *
     * <p>Refused while lessons are scheduled in it. The foreign key would
     * refuse it too -- {@code ON DELETE RESTRICT} -- but a 500 from a
     * constraint tells a user nothing, and "twelve lessons use this period"
     * tells them exactly what to do first.
     */
    @Transactional
    public void delete(UUID id) {
        PeriodSlot slot = find(id);

        long scheduled = entries.countByPeriodSlotId(slot.getId());
        if (scheduled > 0) {
            throw new BusinessRuleException(
                    "%s is used by %d scheduled lesson%s. Clear those first."
                            .formatted(slot.displayName(), scheduled, scheduled == 1 ? "" : "s"));
        }

        slots.delete(slot);
        log.info("Deleted period slot {}", slot.getId());
    }

    // =====================================================================
    // Internals
    // =====================================================================

    PeriodSlot find(UUID id) {
        return slots.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Period", id));
    }

    private void apply(PeriodSlot slot, PeriodSlotRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BusinessRuleException(
                    "A period must end after it starts");
        }

        slot.setLabel(request.label());
        slot.setBreakSlot(request.breakSlot());
        slot.setCampus(resolveCampus(request.campusId()));
    }

    private Campus resolveCampus(UUID campusId) {
        if (campusId == null) {
            return null;
        }
        return campuses.findByUuid(campusId)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
    }

    /**
     * Refuses a slot that overlaps another on the same schedule.
     *
     * <p>Enforced here rather than by the database. An overlap is a range
     * predicate, which PostgreSQL can express only as an EXCLUDE constraint
     * over a {@code btree_gist} index -- an extension this schema does not
     * install, and one that may need elevated privileges in a managed
     * environment. Unlike double-booking, this is not a concurrency-sensitive
     * rule: two administrators racing to create overlapping periods is not a
     * realistic failure, and the cost of losing that race is a tidy-up rather
     * than a teacher in two rooms.
     */
    private void rejectOverlap(PeriodSlot candidate, Long ignoreId) {
        Long campusId = candidate.getCampus() == null ? null : candidate.getCampus().getId();

        for (PeriodSlot existing : slots.findSchedule()) {
            if (ignoreId != null && ignoreId.equals(existing.getId())) {
                continue;
            }
            Long existingCampus =
                    existing.getCampus() == null ? null : existing.getCampus().getId();

            // Only compare slots on the same schedule. A campus's own bell
            // times are allowed to overlap the school-wide ones they replace.
            if (!java.util.Objects.equals(campusId, existingCampus)) {
                continue;
            }
            if (existing.overlaps(candidate.getStartTime(), candidate.getEndTime())) {
                throw new BusinessRuleException(
                        "%s (%s-%s) overlaps %s (%s-%s)".formatted(
                                candidate.displayName(),
                                candidate.getStartTime(), candidate.getEndTime(),
                                existing.displayName(),
                                existing.getStartTime(), existing.getEndTime()));
            }
        }
    }

    PeriodSlotResponse toResponse(PeriodSlot slot) {
        Campus campus = slot.getCampus();
        return new PeriodSlotResponse(
                slot.getUuid(),
                slot.getPeriodNumber(),
                slot.getLabel(),
                slot.displayName(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.isBreakSlot(),
                campus == null ? null : campus.getUuid(),
                campus == null ? null : campus.getName(),
                entries.countByPeriodSlotId(slot.getId()) > 0);
    }
}
