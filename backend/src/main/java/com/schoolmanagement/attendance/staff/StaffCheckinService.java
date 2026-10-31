package com.schoolmanagement.attendance.staff;

import com.schoolmanagement.attendance.staff.dto.CheckinSettingsRequest;
import com.schoolmanagement.attendance.staff.dto.CheckinSettingsResponse;
import com.schoolmanagement.attendance.staff.dto.MarkStaffDayRequest;
import com.schoolmanagement.attendance.staff.dto.ScanOutcome;
import com.schoolmanagement.attendance.staff.dto.ScanRequest;
import com.schoolmanagement.attendance.staff.dto.ScanResult;
import com.schoolmanagement.attendance.staff.dto.StaffDayBoard;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.staff.CheckinToken;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffMapper;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Staff attendance: checking in by ID card, and the register marked by hand.
 *
 * <p>A scan is built to be answered in one short round trip and never to need
 * a decision: on time is Present, after the school's "late after" time is
 * Late, a second scan the same day changes nothing, and every outcome --
 * including a refusal -- is an ordinary answer the scan screen shows for a
 * moment before the next card.
 *
 * <p>Students are not part of this. Their register stays manual.
 */
@Service
public class StaffCheckinService {

    private static final Logger log = LoggerFactory.getLogger(StaffCheckinService.class);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private final StaffRepository staffRepository;
    private final StaffAttendanceRepository attendanceRepository;
    private final StaffCheckinSettingsRepository settingsRepository;
    private final StaffMapper staffMapper;
    private final SchoolClock clock;
    private final CurrentUser currentUser;

    public StaffCheckinService(StaffRepository staffRepository,
                               StaffAttendanceRepository attendanceRepository,
                               StaffCheckinSettingsRepository settingsRepository,
                               StaffMapper staffMapper,
                               SchoolClock clock,
                               CurrentUser currentUser) {
        this.staffRepository = staffRepository;
        this.attendanceRepository = attendanceRepository;
        this.settingsRepository = settingsRepository;
        this.staffMapper = staffMapper;
        this.clock = clock;
        this.currentUser = currentUser;
    }

    // =====================================================================
    // Scanning
    // =====================================================================

    /**
     * One scanned card, at this moment.
     *
     * @param clientAddress the address the request came from, for the network check
     */
    @Transactional
    public ScanResult scan(ScanRequest request, String clientAddress) {
        return scanAt(request, clientAddress, clock.now());
    }

    /** The same, at a given instant: what the tests use to be early or late. */
    @Transactional
    public ScanResult scanAt(ScanRequest request, String clientAddress, Instant now) {
        ZoneId zone = clock.zone();
        LocalDate today = now.atZone(zone).toLocalDate();
        StaffCheckinSettings settings = settings();

        // The site check comes first and reveals nothing about the card.
        SiteCheck.Position position = request.latitude() == null || request.longitude() == null
                ? null
                : new SiteCheck.Position(request.latitude(), request.longitude(), request.accuracyMeters());
        SiteCheck.Result site = SiteCheck.check(settings, clientAddress, position);
        if (!site.allowed()) {
            return empty(ScanOutcome.BLOCKED, today, site.reason());
        }

        CheckinToken.Scanned scanned = CheckinToken.read(request.code()).orElse(null);
        if (scanned != null && scanned.oldCard() && settings.isNewCardsOnly()) {
            return empty(ScanOutcome.OLD_CARD, today, "This is an old card. Please use your new ID card.");
        }
        Staff staff = scanned == null ? null : staffRepository.findByCheckinToken(scanned.token())
                .filter(found -> !found.isDeleted())
                .orElse(null);
        if (staff == null) {
            return empty(ScanOutcome.UNKNOWN_CARD, today,
                    "This card is not recognised. It may belong to another school or have been replaced.");
        }
        if (!staff.isCardOn()) {
            return result(ScanOutcome.CARD_SWITCHED_OFF, staff, null, null, today,
                    "This card has been switched off by the office. Please see the office.");
        }
        if (staff.getStatus() != StaffStatus.ACTIVE) {
            return result(ScanOutcome.NOT_ACTIVE, staff, null, null, today,
                    "%s is not active staff (%s).".formatted(staff.fullName(),
                            staff.getStatus().name().toLowerCase(Locale.ENGLISH).replace('_', ' ')));
        }

        StaffAttendance day = attendanceRepository.findByStaffIdAndAttendanceDate(staff.getId(), today)
                .orElse(null);
        if (day != null && day.getStatus().isAtSchool()) {
            String when = day.getCheckInAt() == null
                    ? "today"
                    : "at " + CLOCK.format(day.getCheckInAt().atZone(zone));
            return result(ScanOutcome.ALREADY_MARKED, staff, day.getStatus(), day.getCheckInAt(), today,
                    "Already marked %s %s.".formatted(label(day.getStatus()), when));
        }

        LocalTime localTime = now.atZone(zone).toLocalTime();
        StaffAttendanceStatus arrival = localTime.isAfter(settings.getLateAfter())
                ? StaffAttendanceStatus.LATE
                : StaffAttendanceStatus.PRESENT;
        if (day == null) {
            day = new StaffAttendance(staff, today, arrival, AttendanceSource.QR, currentUser.id());
        }
        // Someone marked absent or on leave who then arrives is at school after all.
        day.checkIn(arrival, now, currentUser.id(), new ScanOrigin(clientAddress,
                position == null ? null : position.latitude(), position == null ? null : position.longitude(),
                position == null ? null : position.accuracyMeters(), site.distanceMeters(), site.via()));
        attendanceRepository.saveAndFlush(day);

        return result(ScanOutcome.MARKED, staff, arrival, now, today,
                "%s · %s".formatted(label(arrival), CLOCK.format(now.atZone(zone))));
    }

    private ScanResult result(ScanOutcome outcome, Staff staff, StaffAttendanceStatus status,
                              Instant checkInAt, LocalDate today, String message) {
        return new ScanResult(outcome, status, staff.getUuid(), staff.fullName(), staff.getDesignation(),
                staffMapper.photoPath(staff), checkInAt, attendanceRepository.countAtSchool(today), message);
    }

    private ScanResult empty(ScanOutcome outcome, LocalDate today, String message) {
        return new ScanResult(outcome, null, null, null, null, null, null,
                attendanceRepository.countAtSchool(today), message);
    }

    private static String label(StaffAttendanceStatus status) {
        return switch (status) {
            case PRESENT -> "Present";
            case LATE -> "Late";
            case HALF_DAY -> "Half day";
            case ABSENT -> "Absent";
            case LEAVE -> "On leave";
        };
    }

    // =====================================================================
    // The register
    // =====================================================================

    /** Every active staff member and their day; today when no date is given. */
    @Transactional(readOnly = true)
    public StaffDayBoard board(LocalDate date) {
        LocalDate day = date == null ? clock.today() : date;
        Map<Long, StaffAttendance> marked = attendanceRepository.findByAttendanceDate(day).stream()
                .collect(Collectors.toMap(a -> a.getStaff().getId(), Function.identity()));

        // Active staff, plus anyone marked that day who has since left, so a
        // past register still shows who was there.
        Map<Long, Staff> people = new LinkedHashMap<>();
        staffRepository.findAllByStatusAndDeletedAtIsNullOrderByFirstNameAscLastNameAsc(StaffStatus.ACTIVE)
                .forEach(staff -> people.put(staff.getId(), staff));
        marked.values().forEach(a -> people.putIfAbsent(a.getStaff().getId(), a.getStaff()));

        List<StaffDayBoard.Entry> entries = people.values().stream()
                .sorted(Comparator.comparing(Staff::fullName, String.CASE_INSENSITIVE_ORDER))
                .map(staff -> {
                    StaffAttendance a = marked.get(staff.getId());
                    return new StaffDayBoard.Entry(staff.getUuid(), staff.getEmployeeNumber(),
                            staff.fullName(), staff.getDesignation(), staffMapper.photoPath(staff),
                            a == null ? null : a.getStatus(),
                            a == null ? null : a.getCheckInAt(),
                            a == null ? null : a.getSource(),
                            a == null ? null : a.getRemarks(),
                            a == null || a.getSource() != AttendanceSource.QR ? null : new StaffDayBoard.ScanFrom(
                                    a.getScanAddress(), a.getScanDistanceMeters(), a.getScanAccuracyMeters(),
                                    a.getScanCheck()));
                })
                .toList();

        long atSchool = entries.stream().filter(e -> e.status() != null && e.status().isAtSchool()).count();
        long notMarked = entries.stream().filter(e -> e.status() == null).count();
        return new StaffDayBoard(day, settings().getLateAfter(), atSchool, notMarked, entries);
    }

    /** The register marked by hand: the fallback for anyone without a card. */
    @Transactional
    public StaffDayBoard markDay(MarkStaffDayRequest request) {
        if (request.date().isAfter(clock.today())) {
            throw new BusinessRuleException("Attendance cannot be marked for a future date");
        }
        Map<UUID, MarkStaffDayRequest.Entry> byStaff = new LinkedHashMap<>();
        for (MarkStaffDayRequest.Entry entry : request.entries()) {
            if (byStaff.put(entry.staffId(), entry) != null) {
                throw new BusinessRuleException("The same person appears twice");
            }
        }

        Long by = currentUser.id();
        for (MarkStaffDayRequest.Entry entry : byStaff.values()) {
            Staff staff = staffRepository.findByUuid(entry.staffId())
                    .filter(found -> !found.isDeleted())
                    .orElseThrow(() -> ResourceNotFoundException.of("Staff member", entry.staffId()));
            String remarks = entry.remarks() == null || entry.remarks().isBlank() ? null : entry.remarks().trim();

            StaffAttendance day = attendanceRepository.findByStaffIdAndAttendanceDate(staff.getId(), request.date())
                    .orElse(null);
            if (day == null) {
                day = new StaffAttendance(staff, request.date(), entry.status(), AttendanceSource.MANUAL, by);
            }
            day.mark(entry.status(), remarks, by);
            attendanceRepository.save(day);
        }
        log.info("Staff register for {} marked by hand: {} entries", request.date(), byStaff.size());
        return board(request.date());
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Transactional(readOnly = true)
    public CheckinSettingsResponse settingsFor(String clientAddress) {
        return toResponse(settings(), clientAddress);
    }

    @Transactional
    public CheckinSettingsResponse updateSettings(CheckinSettingsRequest request, String clientAddress) {
        if (request.requireLocation() && (request.latitude() == null || request.longitude() == null)) {
            throw new BusinessRuleException("Set the school's location before switching on the location check");
        }
        String networks;
        try {
            networks = SiteCheck.normalise(request.allowedNetworks());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        if (request.requireNetwork() && networks.isEmpty()) {
            throw new BusinessRuleException("Add at least one school internet address before switching on the network check");
        }

        StaffCheckinSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(StaffCheckinSettings::new);
        settings.setLateAfter(request.lateAfter());
        settings.setRequireLocation(request.requireLocation());
        settings.setLatitude(request.latitude());
        settings.setLongitude(request.longitude());
        settings.setRadiusMeters(request.radiusMeters());
        settings.setRequireNetwork(request.requireNetwork());
        settings.setAllowedNetworks(networks.isEmpty() ? null : networks);
        if (request.newCardsOnly() != null) {
            settings.setNewCardsOnly(request.newCardsOnly());
        }
        return toResponse(settingsRepository.save(settings), clientAddress);
    }

    private StaffCheckinSettings settings() {
        return settingsRepository.findFirstByOrderByIdAsc().orElseGet(StaffCheckinSettings::new);
    }

    private static CheckinSettingsResponse toResponse(StaffCheckinSettings s, String clientAddress) {
        return new CheckinSettingsResponse(s.getLateAfter(), s.isRequireLocation(), s.getLatitude(),
                s.getLongitude(), s.getRadiusMeters(), s.isRequireNetwork(), s.getAllowedNetworks(),
                clientAddress, s.isNewCardsOnly());
    }
}
