package com.schoolmanagement.homework;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.homework.dto.HomeworkDtos.AlertSettings;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse;
import com.schoolmanagement.messaging.AlertTexts;
import com.schoolmanagement.messaging.MessagingSettings;
import com.schoolmanagement.messaging.MessagingSettingsRepository;
import com.schoolmanagement.messaging.ParentAlert;
import com.schoolmanagement.messaging.ParentAlertService;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Homework reaching families (owner, 2026-11-06), Homework step two.
 *
 * <ul>
 *   <li>Each evening at the school's time (6 pm unless changed), one message per child listing the subjects
 *       with homework due on the <em>next school day</em> (working days and holidays skipped, the same rule as
 *       the due-day default). Sent once per due day: a Friday's message for Monday is not sent again on
 *       Saturday.</li>
 *   <li>Send now: the poster sends one urgent homework at once; it is then left out of the evening message.</li>
 * </ul>
 *
 * Both go to the phone as the HOMEWORK parent alert (primary guardian, the school's route, quiet hours and
 * opt-outs respected) and to the portal inbox of the student and their portal-enabled guardians.
 */
@Service
public class HomeworkAlertService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    private final HomeworkService homeworkService;
    private final HomeworkRepository homework;
    private final HomeworkSectionRepository homeworkSections;
    private final EnrollmentRepository enrollments;
    private final AcademicSessionRepository sessions;
    private final ParentAlertService alerts;
    private final MessagingSettingsRepository settingsRepository;
    private final ApplicationEventPublisher events;
    private final SchoolClock clock;

    public HomeworkAlertService(HomeworkService homeworkService, HomeworkRepository homework,
                                HomeworkSectionRepository homeworkSections, EnrollmentRepository enrollments,
                                AcademicSessionRepository sessions, ParentAlertService alerts,
                                MessagingSettingsRepository settingsRepository, ApplicationEventPublisher events,
                                SchoolClock clock) {
        this.homeworkService = homeworkService;
        this.homework = homework;
        this.homeworkSections = homeworkSections;
        this.enrollments = enrollments;
        this.sessions = sessions;
        this.alerts = alerts;
        this.settingsRepository = settingsRepository;
        this.events = events;
        this.clock = clock;
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Transactional(readOnly = true)
    public AlertSettings settings() {
        MessagingSettings s = alerts.settings();
        return new AlertSettings(s.isHomeworkEnabled(), s.getHomeworkRoute(), s.getHomeworkSendAt());
    }

    @Transactional
    public AlertSettings updateSettings(AlertSettings request) {
        MessagingSettings s = stored();
        s.setHomeworkEnabled(request.enabled());
        s.setHomeworkRoute(request.route());
        s.setHomeworkSendAt(request.sendAt());
        settingsRepository.save(s);
        return settings();
    }

    // =====================================================================
    // Send now
    // =====================================================================

    /** The poster sends one homework to its sections' families at once. Once only. */
    @Transactional
    public HomeworkResponse sendNow(UUID homeworkId) {
        Homework item = homeworkService.requireOwn(homeworkId);
        if (item.getSentNowAt() != null) {
            throw new BusinessRuleException("This homework was already sent to families.");
        }
        if (item.getDueOn().isBefore(clock.today())) {
            throw new BusinessRuleException("Its due day has passed, so it is not sent.");
        }
        List<Enrollment> pupils = pupilsOf(item);
        String school = alerts.schoolName();
        for (Enrollment pupil : pupils) {
            alerts.raise(ParentAlert.HOMEWORK, pupil.getStudent().getId(),
                    "homework-now:%s:%d".formatted(item.getUuid(), pupil.getStudent().getId()),
                    AlertTexts.homeworkUrgent(pupil.getStudent().fullName(), item.getSubject().getName(),
                            item.getDueOn(), school));
        }
        events.publishEvent(new HomeworkInboxEvent(
                pupils.stream().map(e -> e.getStudent().getId()).toList(),
                "Urgent homework: " + item.getSubject().getName(),
                "Due %s. %s".formatted(item.getDueOn().format(DAY), firstLine(item.getBody()))));
        item.markSentNow(clock.now());
        homework.save(item);
        return homeworkService.view(item);
    }

    // =====================================================================
    // The evening message
    // =====================================================================

    /**
     * Sends the evening message when the school's time has come and it was not yet sent for the next school
     * day. Called every few minutes by {@link HomeworkEveningJob}; tests call it with their own times.
     *
     * @return how many children it was raised for; 0 when not due, switched off, or nothing is due
     */
    @Transactional
    public int sendEveningIfDue(LocalDate today, LocalTime now) {
        MessagingSettings s = stored();
        if (!s.isHomeworkEnabled() || now.isBefore(s.getHomeworkSendAt())) {
            return 0;
        }
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        if (session.isEmpty()) {
            return 0;
        }
        LocalDate due = homeworkService.nextSchoolDay(today);
        if (due.equals(s.getHomeworkSentFor())) {
            return 0;
        }
        // Each section's subjects due that day, leaving out homework already sent as urgent.
        Map<Long, TreeSet<String>> subjectsBySection = new LinkedHashMap<>();
        Map<Long, Section> sectionById = new LinkedHashMap<>();
        List<Homework> dueThatDay = homework.findDueOn(session.get().getId(), due).stream()
                .filter(h -> h.getSentNowAt() == null)
                .toList();
        if (!dueThatDay.isEmpty()) {
            for (HomeworkSection hs : homeworkSections.findForHomework(dueThatDay.stream().map(Homework::getId).toList())) {
                if (hs.getHomework().getSentNowAt() != null) {
                    continue;
                }
                sectionById.put(hs.getSection().getId(), hs.getSection());
                subjectsBySection.computeIfAbsent(hs.getSection().getId(), k -> new TreeSet<>())
                        .add(hs.getHomework().getSubject().getName());
            }
        }
        String school = alerts.schoolName();
        int raised = 0;
        for (Map.Entry<Long, TreeSet<String>> entry : subjectsBySection.entrySet()) {
            List<String> subjects = new ArrayList<>(entry.getValue());
            List<Enrollment> pupils = enrollments.findEnrolledInSection(entry.getKey(), session.get().getId());
            for (Enrollment pupil : pupils) {
                alerts.raise(ParentAlert.HOMEWORK, pupil.getStudent().getId(),
                        "homework:%d:%s".formatted(pupil.getStudent().getId(), due),
                        AlertTexts.homeworkDue(pupil.getStudent().fullName(), subjects, due, school));
                raised++;
            }
            events.publishEvent(new HomeworkInboxEvent(
                    pupils.stream().map(e -> e.getStudent().getId()).toList(),
                    "Homework due " + due.format(DAY),
                    "%s: %s.".formatted(sectionById.get(entry.getKey()).displayName(), String.join(", ", subjects))));
        }
        s.setHomeworkSentFor(due);
        settingsRepository.save(s);
        return raised;
    }

    private List<Enrollment> pupilsOf(Homework item) {
        List<Enrollment> pupils = new ArrayList<>();
        for (HomeworkSection hs : homeworkSections.findForHomework(List.of(item.getId()))) {
            pupils.addAll(enrollments.findEnrolledInSection(hs.getSection().getId(), item.getSession().getId()));
        }
        return pupils;
    }

    private MessagingSettings stored() {
        return settingsRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> settingsRepository.save(new MessagingSettings()));
    }

    static String firstLine(String body) {
        String line = body.strip().split("\\R", 2)[0];
        return line.length() > 140 ? line.substring(0, 139) + "…" : line;
    }
}
