package com.schoolmanagement.messaging;

import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Raises a parent alert: works out who and how, and writes the outbox row.
 * Nothing is sent here; {@link MessageSender} does that, apart from the
 * request that raised it.
 *
 * <p>The alert goes to the student's <strong>primary guardian only</strong>
 * (owner decision), on the channel the school's route gives: WhatsApp when the
 * parent has agreed to it, else SMS. A guardian who opted out, or whose number
 * cannot take a message, gets a SKIPPED row saying so, so the message log
 * shows the school why a parent was not told.
 */
@Service
public class ParentAlertService {

    private static final Logger log = LoggerFactory.getLogger(ParentAlertService.class);

    private final OutboxMessageRepository outbox;
    private final MessagingSettingsRepository settingsRepository;
    private final StudentGuardianRepository studentGuardians;
    private final SchoolRepository schools;
    private final SchoolClock clock;

    public ParentAlertService(OutboxMessageRepository outbox, MessagingSettingsRepository settingsRepository,
                              StudentGuardianRepository studentGuardians, SchoolRepository schools,
                              SchoolClock clock) {
        this.outbox = outbox;
        this.settingsRepository = settingsRepository;
        this.studentGuardians = studentGuardians;
        this.schools = schools;
        this.clock = clock;
    }

    /** The current school's settings, or the defaults. */
    @Transactional(readOnly = true)
    public MessagingSettings settings() {
        return settingsRepository.findFirstByOrderByIdAsc().orElseGet(MessagingSettings::new);
    }

    /** The school's name, as the alerts sign off. */
    public String schoolName() {
        Long schoolId = TenantContext.require();
        return schools.findById(schoolId).map(s -> s.getName()).orElse("the school");
    }

    /**
     * Queues one alert about one student, unless the school has it switched
     * off or the same alert ({@code dedupeKey}) was already raised.
     *
     * @return the row written, or empty when nothing was
     */
    @Transactional
    public Optional<OutboxMessage> raise(ParentAlert alert, Long studentId, String dedupeKey, String body) {
        MessagingSettings settings = settings();
        if (!settings.enabled(alert)) {
            return Optional.empty();
        }
        if (outbox.existsByDedupeKey(dedupeKey)) {
            return Optional.empty();
        }
        OutboxMessage message = new OutboxMessage(alert, studentId, dedupeKey, body);
        address(message, settings, clock.now());
        OutboxMessage saved = outbox.save(message);
        log.debug("Queued {} for student {}: {}", alert, studentId, saved.getStatus());
        return Optional.of(saved);
    }

    /**
     * Decides who and how, on the parent's choices today: queued for the
     * primary guardian's number on the route's channel, not before quiet
     * hours end; or skipped, with the reason. Used again when a message is
     * sent again, so a number corrected since is the one used.
     */
    void address(OutboxMessage message, MessagingSettings settings, Instant now) {
        Optional<Guardian> primary = studentGuardians.findPrimaryForStudent(message.getStudentId())
                .map(StudentGuardian::getGuardian)
                .filter(g -> !g.isDeleted());
        AlertRoute route = settings.route(message.getAlert());
        if (primary.isEmpty()) {
            message.skip(null, null, null, MessageChannel.SMS, "No primary guardian on file", now);
            return;
        }
        Guardian guardian = primary.get();
        boolean agreedToWhatsApp = guardian.getWhatsappAgreedOn() != null;
        MessageChannel channel = route == AlertRoute.SMS || (route == AlertRoute.WHATSAPP_THEN_SMS && !agreedToWhatsApp)
                ? MessageChannel.SMS
                : MessageChannel.WHATSAPP;
        Optional<String> phone = MobileNumber.toE164(guardian.getPhone());

        if (guardian.isAlertsOptOut()) {
            message.skip(guardian.getId(), guardian.fullName(), guardian.getPhone(), channel,
                    "The parent opted out of alerts", now);
        } else if (phone.isEmpty()) {
            message.skip(guardian.getId(), guardian.fullName(), guardian.getPhone(), channel,
                    "The phone number on file cannot take messages", now);
        } else if (route == AlertRoute.WHATSAPP && !agreedToWhatsApp) {
            message.skip(guardian.getId(), guardian.fullName(), phone.get(), channel,
                    "The parent has not agreed to WhatsApp, and this alert goes by WhatsApp only", now);
        } else {
            message.queue(guardian.getId(), guardian.fullName(), phone.get(), channel,
                    QuietHours.nextAllowed(now, clock.zone(), settings.getQuietFrom(), settings.getQuietUntil()));
        }
    }
}
