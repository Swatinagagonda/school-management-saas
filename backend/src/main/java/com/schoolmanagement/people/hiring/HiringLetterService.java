package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.hiring.HiringService.CandidateDetail;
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

    public HiringLetterService(HiringService hiring, HiringLetterRepository letters, CandidateRepository candidates,
                               JdbcTemplate jdbc, SchoolClock clock, CurrentUser currentUser, UserRepository users,
                               AuditLogService audit, PrintLetterheadService letterheads, SchoolRepository schools,
                               FileStorage files) {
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
        byte[] pdf = OfferLetterPdf.write(letterheads.head(), signature, letter);
        return new LetterFile("Offer-letter-" + letter.getSerial() + ".pdf", pdf);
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
