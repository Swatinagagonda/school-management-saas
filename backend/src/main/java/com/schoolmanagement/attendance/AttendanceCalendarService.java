package com.schoolmanagement.attendance;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.AttendanceSettingsResponse;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.dto.HolidayResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What counts as a school day, and which days the school is closed (ATT-5).
 *
 * <p>Separated from {@link AttendanceService} because these rules are consulted
 * from three directions -- marking, the roster screen and the monthly register
 * -- and a single definition of "is this a school day?" is the only way those
 * three can agree. A duplicated rule here would show a teacher a markable
 * register that the server then refuses.
 */
@Service
public class AttendanceCalendarService {

    private final AttendanceSettingsRepository settingsRepository;
    private final HolidayRepository holidayRepository;
    private final CampusRepository campusRepository;

    public AttendanceCalendarService(AttendanceSettingsRepository settingsRepository,
                                     HolidayRepository holidayRepository,
                                     CampusRepository campusRepository) {
        this.settingsRepository = settingsRepository;
        this.holidayRepository = holidayRepository;
        this.campusRepository = campusRepository;
    }

    /**
     * Why a date cannot be marked, or empty when it can.
     *
     * <p>Returns a reason rather than a boolean so the caller can tell the
     * teacher <em>which</em> rule stopped them. "Cannot mark" with no
     * explanation is the kind of message that generates support calls.
     */
    public record Markability(boolean allowed, String reason, boolean overridable) {

        // Named permit/refuse rather than allowed/blocked: a static factory
        // called allowed() would collide with the generated accessor.
        static Markability permit() {
            return new Markability(true, null, false);
        }

        static Markability refuse(String reason, boolean overridable) {
            return new Markability(false, reason, overridable);
        }
    }

    /**
     * Whether attendance may be taken for a section on a date.
     *
     * <p>Three rules, in order of how firmly they hold:
     * <ol>
     *   <li>A future date is <strong>never</strong> markable, override or not.
     *       Attendance is a record of what happened; there is no legitimate
     *       reason to record tomorrow.</li>
     *   <li>A non-working weekday is blocked, but overridable -- schools do
     *       hold classes on a nominal day off.</li>
     *   <li>A declared holiday is blocked, but overridable for the same
     *       reason.</li>
     * </ol>
     */
    public Markability markability(Section section, LocalDate date) {
        if (date.isAfter(LocalDate.now())) {
            // Not overridable at any permission level. A register for a day
            // that has not happened is not a record, it is a guess.
            return Markability.refuse(
                    "Attendance cannot be marked for a future date", false);
        }

        AttendanceSettings settings = settings();

        if (!settings.isWorkingDay(date.getDayOfWeek())) {
            return Markability.refuse(
                    "%s is not a working day for this school".formatted(date.getDayOfWeek()),
                    settings.isAllowHolidayOverride());
        }

        List<Holiday> holidays = holidaysOn(section, date);
        if (!holidays.isEmpty()) {
            return Markability.refuse(
                    "%s is a holiday: %s".formatted(date, holidays.getFirst().getName()),
                    settings.isAllowHolidayOverride());
        }

        return Markability.permit();
    }

    private List<Holiday> holidaysOn(Section section, LocalDate date) {
        Campus campus = section == null || section.getSchoolClass() == null
                ? null
                : section.getSchoolClass().getCampus();

        return campus == null
                ? holidayRepository.findSchoolWideOnDate(date)
                : holidayRepository.findOnDateForCampus(date, campus.getId());
    }

    /**
     * Holidays in a range, as dates, for pivoting the register.
     *
     * <p>One query for the whole month rather than one per day.
     */
    public Set<LocalDate> holidayDatesBetween(LocalDate from, LocalDate to) {
        Set<LocalDate> dates = new HashSet<>();
        holidayRepository.findAllByHolidayDateBetweenOrderByHolidayDateAsc(from, to)
                .forEach(holiday -> dates.add(holiday.getHolidayDate()));
        return dates;
    }

    // =====================================================================
    // Settings
    // =====================================================================

    /**
     * The school's settings, or sensible defaults.
     *
     * <p>Read-only callers get an unsaved instance rather than a row written
     * on their behalf: a GET that quietly inserts is a surprise, and it would
     * fail outright on a read-only transaction.
     */
    public AttendanceSettings settings() {
        return settingsRepository.findFirstBy().orElseGet(AttendanceSettings::defaults);
    }

    @Transactional(readOnly = true)
    public AttendanceSettingsResponse getSettings() {
        return toResponse(settings());
    }

    @Transactional
    public AttendanceSettingsResponse updateSettings(AttendanceSettingsRequest request) {
        AttendanceSettings settings = settingsRepository.findFirstBy()
                .orElseGet(AttendanceSettings::defaults);

        settings.setWorkingDaysFrom(request.workingDays());
        settings.setMinimumPercentage(request.minimumPercentage());
        settings.setNotifyGuardianOnAbsence(request.notifyGuardianOnAbsence());
        settings.setAllowHolidayOverride(request.allowHolidayOverride());

        return toResponse(settingsRepository.save(settings));
    }

    private AttendanceSettingsResponse toResponse(AttendanceSettings settings) {
        return new AttendanceSettingsResponse(
                settings.workingDaySet(),
                settings.getMinimumPercentage().toPlainString(),
                settings.isNotifyGuardianOnAbsence(),
                settings.isAllowHolidayOverride());
    }

    // =====================================================================
    // Holidays
    // =====================================================================

    @Transactional(readOnly = true)
    public List<HolidayResponse> listHolidays(LocalDate from, LocalDate to) {
        return holidayRepository.findAllByHolidayDateBetweenOrderByHolidayDateAsc(from, to)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public HolidayResponse createHoliday(HolidayRequest request) {
        Holiday holiday = new Holiday(request.date(), request.name(), request.holidayType());

        if (request.campusId() != null) {
            holiday.setCampus(campusRepository.findByUuid(request.campusId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Campus", request.campusId())));
        }

        try {
            return toResponse(holidayRepository.saveAndFlush(holiday));
        } catch (DataIntegrityViolationException exception) {
            // Two partial unique indexes guard this: one for school-wide
            // holidays, one per campus. Either way the answer is the same.
            throw DuplicateResourceException.of("Holiday", "date", request.date());
        }
    }

    @Transactional
    public void deleteHoliday(UUID id) {
        Holiday holiday = holidayRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Holiday", id));

        holidayRepository.delete(holiday);
    }

    /**
     * Guards an override attempt.
     *
     * <p>Two conditions, both required: the school must permit overrides at
     * all, and the caller must be allowed to use one. The permission check is
     * the controller's; this is the school-level switch.
     */
    public void requireOverrideAllowed(String reason) {
        if (!settings().isAllowHolidayOverride()) {
            throw new BusinessRuleException(
                    "%s. Enable holiday overrides in attendance settings to mark it anyway."
                            .formatted(reason));
        }
    }

    private HolidayResponse toResponse(Holiday holiday) {
        return new HolidayResponse(
                holiday.getUuid(),
                holiday.getHolidayDate(),
                holiday.getName(),
                holiday.getHolidayType(),
                holiday.getCampus() == null ? null : holiday.getCampus().getUuid(),
                holiday.getCampus() == null ? null : holiday.getCampus().getName(),
                holiday.appliesToWholeSchool());
    }
}
