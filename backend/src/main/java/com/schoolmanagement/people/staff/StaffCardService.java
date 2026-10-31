package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.dto.StaffCardCheck;
import com.schoolmanagement.people.staff.dto.StaffCardStatus;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLConnection;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * A staff ID card's life after printing: the office switches it off and on,
 * or issues a new one for a lost card; anyone on the staff checks a scanned
 * card on the verify page. Staff cards only -- student cards carry no code.
 *
 * <p>The card's code never leaves this class in an answer, a log line or an
 * error message: whoever holds it checks in as that person.
 */
@Service
public class StaffCardService {

    private static final Logger log = LoggerFactory.getLogger(StaffCardService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    public static final String CARD_SWITCHED_OFF = "STAFF_CARD_SWITCHED_OFF";
    public static final String CARD_SWITCHED_ON = "STAFF_CARD_SWITCHED_ON";
    public static final String CARD_REISSUED = "STAFF_CARD_REISSUED";

    private final StaffRepository staffRepository;
    private final StaffService staffService;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final AuditLogService audit;
    private final SchoolClock clock;
    private final FileStorage files;

    public StaffCardService(StaffRepository staffRepository, StaffService staffService, UserRepository users,
                            CurrentUser currentUser, AuditLogService audit, SchoolClock clock, FileStorage files) {
        this.staffRepository = staffRepository;
        this.staffService = staffService;
        this.users = users;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public StaffCardStatus status(UUID staffId) {
        return status(find(staffId));
    }

    /** The card stops working at once, on the verify page and at check-in. Its code is kept. */
    @Transactional
    public StaffCardStatus switchOff(UUID staffId, String reason) {
        Staff staff = find(staffId);
        if (!staff.isCardOn()) {
            throw new BusinessRuleException(staff.fullName() + "'s card is already switched off.");
        }
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        staff.switchCardOff(why, currentUser.id(), clock.now());
        staffRepository.save(staff);
        audit.record(CARD_SWITCHED_OFF, "STAFF", staff.getUuid().toString(), Map.of("cardOn", true),
                describe(false, why));
        log.info("Staff {}: ID card switched off by user {}", staff.getId(), currentUser.id());
        return status(staff);
    }

    @Transactional
    public StaffCardStatus switchOn(UUID staffId) {
        Staff staff = find(staffId);
        if (staff.isCardOn()) {
            throw new BusinessRuleException(staff.fullName() + "'s card is already switched on.");
        }
        Map<String, Object> before = describe(false, staff.getCardSwitchedOffReason());
        staff.switchCardOn();
        staffRepository.save(staff);
        audit.record(CARD_SWITCHED_ON, "STAFF", staff.getUuid().toString(), before, Map.of("cardOn", true));
        log.info("Staff {}: ID card switched on by user {}", staff.getId(), currentUser.id());
        return status(staff);
    }

    /** For a lost or stolen card: a new code, so the old card stops working; the new card is on. */
    @Transactional
    public StaffCardStatus reissue(UUID staffId) {
        staffService.reissueCard(staffId);
        Staff staff = find(staffId);
        audit.record(CARD_REISSUED, "STAFF", staff.getUuid().toString(), null, Map.of("cardOn", true));
        return status(staff);
    }

    /**
     * What a scanned card says, for anyone on this school's staff. Another
     * school's card, a replaced card and a code that was never issued all
     * read the same: not one of this school's current cards.
     */
    @Transactional(readOnly = true)
    public StaffCardCheck check(String code) {
        Staff staff = CheckinToken.fromScan(code)
                .flatMap(staffRepository::findByCheckinToken)
                .filter(found -> !found.isDeleted())
                .orElse(null);
        if (staff == null) {
            return new StaffCardCheck(StaffCardCheck.Result.UNKNOWN,
                    "This is not one of your school's current staff cards. It may belong to another school, "
                            + "or it has been replaced by a new card.", null, null, null);
        }
        String reason = null;
        if (!staff.getStatus().isCurrentlyEmployed()) {
            reason = staff.fullName() + " no longer works here.";
        } else if (!staff.isCardOn()) {
            reason = "The office switched this card off on "
                    + DAY.format(staff.getCardSwitchedOffAt().atZone(clock.zone()))
                    + (staff.getCardSwitchedOffReason() == null ? "." : ": " + staff.getCardSwitchedOffReason());
        }
        return new StaffCardCheck(reason == null ? StaffCardCheck.Result.VALID : StaffCardCheck.Result.NOT_VALID,
                reason, staff.fullName(), staff.getDesignation(), photo(staff));
    }

    // =====================================================================

    private StaffCardStatus status(Staff staff) {
        String by = staff.getCardSwitchedOffBy() == null ? null
                : users.findById(staff.getCardSwitchedOffBy()).map(User::fullName).orElse(null);
        return new StaffCardStatus(staff.isCardOn(), staff.getCardSwitchedOffAt(), staff.getCardSwitchedOffReason(), by);
    }

    private static Map<String, Object> describe(boolean on, String reason) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("cardOn", on);
        if (reason != null) {
            values.put("reason", reason);
        }
        return values;
    }

    private String photo(Staff staff) {
        if (staff.getPhotoUrl() == null) {
            return null;
        }
        return files.read(TenantContext.require(), staff.getPhotoUrl()).map(bytes -> {
            String type;
            try {
                type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(bytes));
            } catch (IOException e) {
                type = null;
            }
            return "data:" + (type == null ? "image/jpeg" : type) + ";base64," + Base64.getEncoder().encodeToString(bytes);
        }).orElse(null);
    }

    private Staff find(UUID id) {
        return staffRepository.findByUuid(id)
                .filter(staff -> !staff.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", id));
    }
}
