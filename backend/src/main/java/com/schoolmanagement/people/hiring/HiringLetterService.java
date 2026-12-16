package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.hiring.HiringService.CandidateDetail;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.school.PrintLetterheadService;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hiring letters, step H2 (owner, 2026-12-16): the offer letter. Issued only for a Selected candidate (or Offer sent,
 * as a new version), with the pay set and a proposed joining date; issuing moves the candidate to Offer sent. Each
 * letter takes the next serial for its school, year and kind (OFFER-2026-0001) from a counter in the database, which is
 * never stepped back, so no serial is ever used twice. An offer letter shows the pay, so only hiring:pay issues or
 * opens one. A reprint prints what the letter kept. A download, so a read-only school can still print.
 */
@Service
public class HiringLetterService {

    public static final String ISSUED = "HIRING_LETTER_ISSUED";

    /** The optional lines typed for one offer letter (no template editor; owner, 2026-12-15). */
    public record OfferRequest(
            @NotNull(message = "Give the proposed date of joining") LocalDate joiningOn,
            @Size(max = 150) String reportingTo,
            @Size(max = 100) String probation,
            @Size(max = 100) String workingHours,
            @Size(max = 500) String note,
            Long version) {
    }

    /** The optional lines typed for one joining letter (owner, 2026-12-16, step H4). */
    public record JoiningRequest(
            @Size(max = 150) String reportingTo,
            @Size(max = 100) String workingHours,
            @Size(max = 500) String note) {
    }

    /** The one optional line typed for an experience certificate (owner, 2026-12-16, step H5). */
    public record ExperienceRequest(@Size(max = 300) String note) {
    }

    /** A PDF and the name to save it under. */
    public record LetterFile(String fileName, byte[] pdf) {
    }

    private final HiringService hiring;
    private final HiringLetterRepository letters;
    private final CandidateRepository candidates;
    private final JdbcTemplate jdbc;
    private final SchoolClock clock;
    private final CurrentUser currentUser;
    private final UserRepository users;
    private final AuditLogService audit;
    private final PrintLetterheadService letterheads;
    private final SchoolRepository schools;
    private final FileStorage files;
    private final StaffRepository staff;

    public HiringLetterService(HiringService hiring, HiringLetterRepository letters, CandidateRepository candidates,
                               JdbcTemplate jdbc, SchoolClock clock, CurrentUser currentUser, UserRepository users,
                               AuditLogService audit, PrintLetterheadService letterheads, SchoolRepository schools,
                               FileStorage files, StaffRepository staff) {
        this.hiring = hiring;
        this.letters = letters;
        this.candidates = candidates;
        this.jdbc = jdbc;
        this.clock = clock;
        this.currentUser = currentUser;
        this.users = users;
        this.audit = audit;
        this.letterheads = letterheads;
        this.schools = schools;
        this.files = files;
        this.staff = staff;
    }

    @Transactional
    public CandidateDetail offer(UUID candidateId, OfferRequest request) {
        requirePay();
        Candidate c = hiring.findCandidate(candidateId);
        HiringService.checkVersion(c, request.version());
        if (c.getStage() != HiringStage.SELECTED && c.getStage() != HiringStage.OFFER_SENT) {
            throw new BusinessRuleException("An offer letter is issued once the candidate is Selected; "
                    + c.fullName() + " is " + HiringService.label(c.getStage()) + ".");
        }
        if (c.getOfferedPay() == null) {
            throw new BusinessRuleException("Set the pay offered to " + c.fullName() + " first.");
        }
        LocalDate today = clock.today();
        if (request.joiningOn().isBefore(today)) {
            throw new BusinessRuleException("The proposed date of joining cannot be in the past.");
        }
        HiringLetter letter = letters.saveAndFlush(HiringLetter.offer(c, nextSerial(LetterKind.OFFER, today.getYear()),
                today, issuer(), request.joiningOn(), c.getOfferedPay(), blank(request.reportingTo()),
                blank(request.probation()), blank(request.workingHours()), blank(request.note())));
        if (c.getStage() == HiringStage.SELECTED) {
            c.moveTo(HiringStage.OFFER_SENT, today);
            candidates.saveAndFlush(c);
        }
        audit.record(ISSUED, "HIRING_LETTER", letter.getUuid().toString(), null,
                Map.of("serial", letter.getSerial(), "kind", letter.getKind().name()));
        return hiring.detailOf(c);
    }

    /** The letter as printed when it was issued. An offer letter shows the pay, so only hiring:pay opens one. */
    @Transactional(readOnly = true)
    public LetterFile pdf(UUID letterId) {
        HiringLetter letter = letters.findByUuid(letterId)
                .orElseThrow(() -> ResourceNotFoundException.of("Letter", letterId));
        if (letter.getKind() == LetterKind.OFFER) {
            requirePay();
        }
        Long schoolId = TenantContext.require();
        byte[] signature = schools.findById(schoolId).map(School::getSignatureUrl)
                .flatMap(key -> files.read(schoolId, key)).orElse(null);
        if (letter.getKind() == LetterKind.EXPERIENCE) {
            String number = letter.getStaff() == null ? null : letter.getStaff().getEmployeeNumber();
            return new LetterFile("Experience-certificate-" + letter.getSerial() + ".pdf",
                    ExperienceCertificatePdf.write(letterheads.head(), signature, letter, number));
        }
        if (letter.getKind() == LetterKind.JOINING) {
            String number = letter.getStaff() == null ? null : letter.getStaff().getEmployeeNumber();
            return new LetterFile("Joining-letter-" + letter.getSerial() + ".pdf",
                    JoiningLetterPdf.write(letterheads.head(), signature, letter, number));
        }
        byte[] pdf = OfferLetterPdf.write(letterheads.head(), signature, letter);
        return new LetterFile("Offer-letter-" + letter.getSerial() + ".pdf", pdf);
    }

    /**
     * A joining letter for a staff member who is working here now (step H4): any staff member, whether or not they came
     * through hiring; linked to their candidate when they did. No pay on it. A new version gets a new serial.
     */
    @Transactional
    public List<HiringService.LetterView> joining(UUID staffId, JoiningRequest request) {
        Staff s = staff.findByUuid(staffId).orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId));
        if (!s.getStatus().isCurrentlyEmployed()) {
            throw new BusinessRuleException("A joining letter is for someone working here now; " + s.fullName() + " is not.");
        }
        LocalDate today = clock.today();
        Candidate from = candidates.findByStaff(s).orElse(null);
        HiringLetter letter = letters.saveAndFlush(HiringLetter.joining(s, from, nextSerial(LetterKind.JOINING, today.getYear()),
                today, issuer(), blank(request.reportingTo()), blank(request.workingHours()), blank(request.note())));
        audit.record(ISSUED, "HIRING_LETTER", letter.getUuid().toString(), null,
                Map.of("serial", letter.getSerial(), "kind", letter.getKind().name()));
        return staffLetters(staffId);
    }

    /**
     * An experience certificate (step H5): for someone working here now ("is working with us ... since ...") or who has
     * left, Resigned or Terminated ("worked with us ... from ... to ..."), from the real staff record. Not while
     * suspended. No reason for leaving and no judgement of the person; the one optional line is the school's own.
     */
    @Transactional
    public List<HiringService.LetterView> experience(UUID staffId, ExperienceRequest request) {
        Staff s = staff.findByUuid(staffId).orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId));
        boolean working = s.getStatus().isCurrentlyEmployed();
        boolean left = s.getStatus() == com.schoolmanagement.people.staff.StaffStatus.RESIGNED
                || s.getStatus() == com.schoolmanagement.people.staff.StaffStatus.TERMINATED;
        if (!working && !left) {
            throw new BusinessRuleException("An experience certificate is not issued while " + s.fullName() + " is suspended.");
        }
        if (left && s.getLeftOn() == null) {
            throw new BusinessRuleException("Add " + s.fullName() + "'s last working day on their staff record first.");
        }
        LocalDate today = clock.today();
        Candidate from = candidates.findByStaff(s).orElse(null);
        HiringLetter letter = letters.saveAndFlush(HiringLetter.experience(s, from,
                nextSerial(LetterKind.EXPERIENCE, today.getYear()), today, issuer(), blank(request.note())));
        audit.record(ISSUED, "HIRING_LETTER", letter.getUuid().toString(), null,
                Map.of("serial", letter.getSerial(), "kind", letter.getKind().name()));
        return staffLetters(staffId);
    }

    /** A staff member's hiring letters, newest first; an offer letter opens only with hiring:pay. */
    @Transactional(readOnly = true)
    public List<HiringService.LetterView> staffLetters(UUID staffId) {
        Staff s = staff.findByUuid(staffId).orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId));
        boolean pay = currentUser.has(HiringService.PAY);
        List<HiringLetter> all = new java.util.ArrayList<>(letters.findByStaffOrderByIssuedOnDescIdDesc(s));
        candidates.findByStaff(s).ifPresent(c -> letters.findByCandidateOrderByIssuedOnDescIdDesc(c).stream()
                .filter(l -> all.stream().noneMatch(x -> x.getId().equals(l.getId()))).forEach(all::add));
        all.sort(java.util.Comparator.comparing(HiringLetter::getIssuedOn).thenComparing(HiringLetter::getId).reversed());
        return all.stream().map(l -> new HiringService.LetterView(l.getUuid(), l.getKind(), l.getSerial(), l.getIssuedOn(),
                l.getIssuedBy(), l.getJoiningOn(), l.getKind() != LetterKind.OFFER || pay)).toList();
    }

    // =====================================================================

    private void requirePay() {
        if (!currentUser.has(HiringService.PAY)) {
            throw new AccessDeniedException("An offer letter shows the pay, so it needs the offered pay permission.");
        }
    }

    /** The next serial for this school, year and kind, taken in the database so two offices never get the same one. */
    private String nextSerial(LetterKind kind, int year) {
        Integer n = jdbc.queryForObject("""
                INSERT INTO hiring_letter_counters (school_id, year, kind, last_number) VALUES (?, ?, ?, 1)
                ON CONFLICT (school_id, year, kind) DO UPDATE SET last_number = hiring_letter_counters.last_number + 1
                RETURNING last_number""", Integer.class, TenantContext.require(), year, kind.name());
        return "%s-%d-%04d".formatted(kind.prefix(), year, n);
    }

    private String issuer() {
        Long id = currentUser.id();
        return id == null ? "Unknown" : users.findById(id).map(u -> u.fullName()).orElse("Unknown");
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
