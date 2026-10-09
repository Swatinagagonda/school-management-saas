package com.schoolmanagement.messaging;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.messaging.dto.MessagingDtos;
import com.schoolmanagement.messaging.provider.MessageProviders;
import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The parent alert screens: settings, the message log, sending again, a guardian's choices. */
@Service
public class MessagingService {

    private final MessagingSettingsRepository settingsRepository;
    private final OutboxMessageRepository outbox;
    private final ParentAlertService alerts;
    private final MessageProviders providers;
    private final StudentRepository students;
    private final GuardianRepository guardians;
    private final StudentGuardianRepository studentGuardians;
    private final SchoolClock clock;

    public MessagingService(MessagingSettingsRepository settingsRepository, OutboxMessageRepository outbox,
                            ParentAlertService alerts, MessageProviders providers, StudentRepository students,
                            GuardianRepository guardians, StudentGuardianRepository studentGuardians,
                            SchoolClock clock) {
        this.settingsRepository = settingsRepository;
        this.outbox = outbox;
        this.alerts = alerts;
        this.providers = providers;
        this.students = students;
        this.guardians = guardians;
        this.studentGuardians = studentGuardians;
        this.clock = clock;
    }

    // ----------------------------------------------------------- settings

    @Transactional(readOnly = true)
    public MessagingDtos.Settings settings() {
        return toDto(alerts.settings());
    }

    @Transactional
    public MessagingDtos.Settings updateSettings(MessagingDtos.Settings request) {
        MessagingSettings s = settingsRepository.findFirstByOrderByIdAsc().orElseGet(MessagingSettings::new);
        s.setAbsenceEnabled(request.absenceEnabled());
        s.setAbsenceRoute(request.absenceRoute());
        s.setFeeRemindersEnabled(request.feeRemindersEnabled());
        s.setFeeRoute(request.feeRoute());
        s.setResultsEnabled(request.resultsEnabled());
        s.setResultsRoute(request.resultsRoute());
        s.setReminderDaysBefore(request.reminderDaysBefore());
        s.setOverdueRepeatDays(request.overdueRepeatDays());
        s.setOverdueMax(request.overdueMax());
        s.setRemindLateFeeExempt(request.remindLateFeeExempt());
        s.setQuietFrom(request.quietFrom());
        s.setQuietUntil(request.quietUntil());
        s.setDailyCap(request.dailyCap());
        s.setPaymentReceiptsEnabled(request.paymentReceiptsEnabled());
        return toDto(settingsRepository.save(s));
    }

    private static MessagingDtos.Settings toDto(MessagingSettings s) {
        return new MessagingDtos.Settings(s.isAbsenceEnabled(), s.getAbsenceRoute(), s.isFeeRemindersEnabled(),
                s.getFeeRoute(), s.isResultsEnabled(), s.getResultsRoute(), s.getReminderDaysBefore(),
                s.getOverdueRepeatDays(), s.getOverdueMax(), s.isRemindLateFeeExempt(), s.getQuietFrom(),
                s.getQuietUntil(), s.getDailyCap(), s.isPaymentReceiptsEnabled());
    }

    // ----------------------------------------------------------------- log

    /** The log, newest first, between two school days (inclusive). */
    @Transactional(readOnly = true)
    public PageResponse<MessagingDtos.Entry> log(OutboxStatus status, ParentAlert alert, LocalDate from,
                                                 LocalDate to, int page, int size) {
        ZoneId zone = clock.zone();
        LocalDate today = clock.today();
        LocalDate start = from == null ? today.minusDays(30) : from;
        LocalDate end = to == null ? today : to;
        Page<OutboxMessage> rows = outbox.search(status, alert, start.atStartOfDay(zone).toInstant(),
                end.plusDays(1).atStartOfDay(zone).toInstant(),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                        Sort.by(Sort.Direction.DESC, "createdAt", "id")));

        Map<Long, String> names = new HashMap<>();
        students.findAllById(rows.getContent().stream().map(OutboxMessage::getStudentId)
                        .filter(java.util.Objects::nonNull).distinct().toList())
                .forEach(s -> names.put(s.getId(), s.fullName()));
        return PageResponse.from(rows, m -> entry(m, names.get(m.getStudentId())));
    }

    private static MessagingDtos.Entry entry(OutboxMessage m, String studentName) {
        return new MessagingDtos.Entry(m.getUuid(), m.getCreatedAt(), m.getAlert(), studentName, m.getRecipientName(),
                MobileNumber.mask(m.getPhone()), m.getChannel(), m.getStatus(), m.getDetail(), m.getBody(),
                m.getAttempts(), m.getHandedOverAt(),
                m.getStatus() == OutboxStatus.FAILED || m.getStatus() == OutboxStatus.SKIPPED);
    }

    /**
     * A failed or skipped message, queued again: to the primary guardian as
     * they are on file now (a corrected number is used), still respecting
     * opt-out, quiet hours and the daily cap.
     */
    @Transactional
    public MessagingDtos.Entry sendAgain(UUID id) {
        OutboxMessage message = outbox.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Message", id));
        if (message.getStatus() != OutboxStatus.FAILED && message.getStatus() != OutboxStatus.SKIPPED) {
            throw new BusinessRuleException("Only a failed or skipped message can be sent again");
        }
        alerts.address(message, alerts.settings(), clock.now());
        if (message.getStatus() != OutboxStatus.QUEUED) {
            throw new BusinessRuleException("This message still cannot be sent: " + message.getDetail());
        }
        String name = message.getStudentId() == null ? null
                : students.findById(message.getStudentId()).map(Student::fullName).orElse(null);
        return entry(outbox.save(message), name);
    }

    @Transactional(readOnly = true)
    public MessagingDtos.Summary summary() {
        MessagingSettings settings = alerts.settings();
        ZoneId zone = clock.zone();
        LocalDate today = clock.today();
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        long handed = outbox.countHandedOverSince(dayStart);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
        long month = outbox.countDeliveredBetween(monthStart, today.plusDays(1).atStartOfDay(zone).toInstant());
        long queued = outbox.search(OutboxStatus.QUEUED, null, Instant.EPOCH, Instant.now().plusSeconds(86_400 * 2),
                PageRequest.of(0, 1)).getTotalElements();
        return new MessagingDtos.Summary(providers.allTest(),
                providers.forChannel(MessageChannel.SMS).name(),
                providers.forChannel(MessageChannel.WHATSAPP).name(),
                handed, settings.getDailyCap(), today.equals(settings.getCapWarnedOn()), month, queued);
    }

    // ------------------------------------------------- a guardian's choices

    /**
     * Records a parent's choices: opted out of alerts, and agreed to
     * WhatsApp (dated the day it is first recorded).
     */
    @Transactional
    public void setGuardianAlerts(UUID studentId, UUID guardianId, MessagingDtos.GuardianAlerts request) {
        Student student = students.findByUuid(studentId).filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        Guardian guardian = guardians.findByUuidAndDeletedAtIsNull(guardianId)
                .orElseThrow(() -> ResourceNotFoundException.of("Guardian", guardianId));
        studentGuardians.findByStudentIdAndGuardianId(student.getId(), guardian.getId())
                .orElseThrow(() -> new ResourceNotFoundException("That guardian is not linked to this student"));
        guardian.setAlertsOptOut(request.alertsOptOut());
        if (!request.whatsappAgreed()) {
            guardian.setWhatsappAgreedOn(null);
        } else if (guardian.getWhatsappAgreedOn() == null) {
            guardian.setWhatsappAgreedOn(clock.today());
        }
        guardians.save(guardian);
    }
}
