package com.schoolmanagement.platform.session;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.session.dto.AcademicSessionRequest;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Academic years for the caller's school.
 *
 * <p>Everything dated in the product hangs off a session, so the rules here
 * are stricter than they look: exactly one session is current, sessions may
 * not overlap, and a session that already has data cannot be reshaped freely.
 */
@Service
public class AcademicSessionService {

    private static final Logger log = LoggerFactory.getLogger(AcademicSessionService.class);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final AcademicSessionRepository sessionRepository;

    private final AuditLogService audit;

    public AcademicSessionService(AcademicSessionRepository sessionRepository, AuditLogService audit) {
        this.audit = audit;
        this.sessionRepository = sessionRepository;
    }

    @Transactional(readOnly = true)
    public List<AcademicSessionResponse> list() {
        return sessionRepository.findAllByOrderByStartDateDesc().stream()
                .map(AcademicSessionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AcademicSessionResponse getCurrent() {
        return sessionRepository.findByCurrentTrue()
                .map(AcademicSessionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No academic session is currently set for this school"));
    }

    @Transactional
    public AcademicSessionResponse create(AcademicSessionRequest request) {
        validateDates(request);

        if (sessionRepository.findByName(request.name()).isPresent()) {
            throw DuplicateResourceException.of("Academic session", "name", request.name());
        }
        rejectOverlap(request, null);

        // The first session a school creates becomes current automatically;
        // otherwise a school would have sessions but no default, and every
        // dated screen would have nothing to show.
        boolean makeCurrent = sessionRepository.findByCurrentTrue().isEmpty();

        AcademicSession session = sessionRepository.save(new AcademicSession(
                request.name(), request.startDate(), request.endDate(), makeCurrent));

        return AcademicSessionResponse.from(session);
    }

    @Transactional
    public AcademicSessionResponse update(UUID id, AcademicSessionRequest request) {
        validateDates(request);
        AcademicSession session = find(id);

        sessionRepository.findByName(request.name())
                .filter(other -> !other.getId().equals(session.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Academic session", "name", request.name());
                });
        rejectOverlap(request, session.getId());
        keepMarkedDaysInside(session, request);

        session.setName(request.name());
        session.setStartDate(request.startDate());
        session.setEndDate(request.endDate());

        return AcademicSessionResponse.from(sessionRepository.save(session));
    }

    /**
     * Makes a session the current one.
     *
     * <p>The previous current session is demoted and flushed first: a partial
     * unique index allows only one current session per school, so promoting
     * before demoting would violate it mid-transaction. Enforcing this in the
     * database rather than in code matters because two administrators can do
     * this simultaneously.
     */
    @Transactional
    public AcademicSessionResponse setCurrent(UUID id) {
        AcademicSession session = find(id);

        if (session.isCurrent()) {
            return AcademicSessionResponse.from(session);
        }

        String before = sessionRepository.findByCurrentTrue().map(AcademicSession::getName).orElse("");
        sessionRepository.findByCurrentTrue().ifPresent(existing -> {
            existing.setCurrent(false);
            sessionRepository.saveAndFlush(existing);
        });

        session.setCurrent(true);
        log.info("Current academic session changed to {}", session.getName());
        // Who switched the school year, and when (owner, 2026-11-06: it was not recorded).
        audit.record("SESSION_SET_CURRENT", "ACADEMIC_SESSION", session.getUuid().toString(),
                Map.of("current", before), Map.of("current", session.getName()));
        return AcademicSessionResponse.from(sessionRepository.save(session));
    }

    // ---------------------------------------------------------------------

    private AcademicSession find(UUID id) {
        return sessionRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Academic session", id));
    }

    /**
     * A session is never shortened past days whose registers are already
     * marked: those days would sit outside their own session and drop out of
     * its reports. Making a session longer is always fine.
     */
    private void keepMarkedDaysInside(AcademicSession session, AcademicSessionRequest request) {
        LocalDate first = sessionRepository.firstMarkedDay(session.getId());
        LocalDate last = sessionRepository.lastMarkedDay(session.getId());
        if (first != null && request.startDate().isAfter(first)) {
            throw new BusinessRuleException("Attendance is already marked on %s, before the new start date. Keep the start on or before %s."
                    .formatted(first.format(DAY), first.format(DAY)));
        }
        if (last != null && request.endDate().isBefore(last)) {
            throw new BusinessRuleException("Attendance is already marked on %s, after the new end date. Keep the end on or after %s."
                    .formatted(last.format(DAY), last.format(DAY)));
        }
    }

    private void validateDates(AcademicSessionRequest request) {
        if (!request.endDate().isAfter(request.startDate())) {
            throw new BusinessRuleException("The end date must be after the start date");
        }
    }

    /**
     * Sessions must not overlap.
     *
     * <p>Without this, a date could belong to two sessions and every
     * "which session does this attendance record belong to?" question would
     * have two answers.
     */
    private void rejectOverlap(AcademicSessionRequest request, Long excludeId) {
        sessionRepository.findAll().stream()
                .filter(existing -> excludeId == null || !existing.getId().equals(excludeId))
                .filter(existing -> request.startDate().isBefore(existing.getEndDate())
                        && existing.getStartDate().isBefore(request.endDate()))
                .findFirst()
                .ifPresent(clash -> {
                    throw new BusinessRuleException(
                            "These dates overlap the session '%s' (%s to %s)"
                                    .formatted(clash.getName(), clash.getStartDate(), clash.getEndDate()));
                });
    }
}
