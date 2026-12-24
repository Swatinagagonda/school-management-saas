package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Staff hiring, step H1 (owner, 2026-12-15): candidates, their stages and interview rounds.
 *
 * <ul>
 *   <li>Stages move forward only, or to Rejected or Withdrawn ({@link HiringStage#next()}); Joined is set only by the
 *       joining step (H3).</li>
 *   <li>An edit or a stage change carries the version the person saw; if someone else changed the candidate since,
 *       nothing is saved and they are told to reload (409).</li>
 *   <li>A joined candidate is never deleted; deleting asks to be confirmed on the screen first.</li>
 *   <li>Rejected and Withdrawn candidates are removed with their rounds 12 months after that stage
 *       ({@link #removeOld}); joined ones never are.</li>
 *   <li>Never an Aadhaar number. The school wall and the campus limit are the database's (V82).</li>
 * </ul>
 */
@Service
public class HiringService {

    private static final Logger log = LoggerFactory.getLogger(HiringService.class);

    public static final String ADDED = "HIRING_CANDIDATE_ADDED";
    public static final String CHANGED = "HIRING_CANDIDATE_CHANGED";
    public static final String STAGE_CHANGED = "HIRING_STAGE_CHANGED";
    public static final String DELETED = "HIRING_CANDIDATE_DELETED";
    public static final String PAY_SET = "HIRING_PAY_SET";
    /** Who sees and sets the offered pay (owner, 2026-12-15: a switch of its own). */
    public static final String PAY = "hiring:pay";
    /** How long a Rejected or Withdrawn candidate is kept (owner, 2026-12-15). */
    public static final int KEEP_MONTHS = 12;

    public record CandidateRequest(
            @NotBlank(message = "First name is required") @Size(max = 80) String firstName,
            @NotBlank(message = "Last name is required") @Size(max = 80) String lastName,
            @NotBlank(message = "Phone number is required") @PhoneNumber @Size(max = 30) String phone,
            @Email(message = "Enter a valid email address") @Size(max = 255) String email,
            @NotBlank(message = "Say which post they applied for") @Size(max = 100) String appliedFor,
            @NotNull(message = "Choose the staff type") StaffType staffType,
            @NotNull(message = "Give the day they applied") LocalDate appliedOn,
            UUID campusId,
            @Size(max = 2000) String notes,
            /** The version the person saw; needed for a change, not for a new candidate. */
            Long version,
            @Size(max = 200) String qualification,
            @Min(value = 0, message = "Years of experience cannot be below 0")
            @Max(value = 60, message = "Years of experience can be at most 60") Integer experienceYears,
            /** DPDP: how the candidate agreed to the school's notice; needed for a new candidate, never changed. */
            ConsentHow consentHow,
            /** Optional (V89): agreed to be kept on file for future openings; null leaves it as it is. */
            Boolean keepOnFile) {

        /** The details without the newer optional ones (V88). */
        public CandidateRequest(String firstName, String lastName, String phone, String email, String appliedFor,
                                StaffType staffType, LocalDate appliedOn, UUID campusId, String notes, Long version) {
            this(firstName, lastName, phone, email, appliedFor, staffType, appliedOn, campusId, notes, version,
                    null, null, null, null);
        }
    }

    /** A month's pay offered, with the version seen. */
    public record PayRequest(
            @NotNull(message = "Give the pay offered") @DecimalMin(value = "1.00", message = "The pay must be more than zero")
            @Digits(integer = 10, fraction = 2, message = "Give the pay in rupees and paise") BigDecimal offeredPay,
            Long version) {
    }

    public record StageRequest(@NotNull(message = "Choose the stage") HiringStage stage, Long version) {
    }

    public record RoundRequest(
            @NotBlank(message = "Name the round") @Size(max = 100) String roundName,
            @NotBlank(message = "Say who interviewed") @Size(max = 150) String interviewer,
            @NotNull(message = "Give the day of the round") LocalDate heldOn,
            @NotNull(message = "Choose the result") RoundResult result,
            @Size(max = 1000) String notes) {
    }

    public record CandidateView(UUID id, String firstName, String lastName, String fullName, String phone, String email,
                                String appliedFor, StaffType staffType, LocalDate appliedOn, HiringStage stage,
                                LocalDate stageOn, List<HiringStage> nextStages, UUID campusId, String campusName,
                                String notes, long version,
                                /** Only for those with hiring:pay; never sent to anyone else. */
                                BigDecimal offeredPay,
                                /** The staff record made when they joined (H3). */
                                UUID staffId, String staffNumber,
                                /** V88: optional details, the resume (if any), where they came from, and DPDP consent. */
                                String qualification, Integer experienceYears, Resume resume, CandidateSource source,
                                Instant consentAt, ConsentHow consentHow, String consentNotice,
                                /** V89: kept on file for future openings, and since when. */
                                boolean keepOnFile, Instant keepOnFileAt) {
    }

    /** The resume as listed: its name, type and size; the file itself only through its own address. */
    public record Resume(String fileName, String contentType, int size) {
    }

    /** A letter as listed: never the pay; {@code canOpen} says whether this person may open it. */
    public record LetterView(UUID id, LetterKind kind, String serial, LocalDate issuedOn, String issuedBy,
                             LocalDate joiningOn, boolean canOpen) {
    }

    public record RoundView(UUID id, String roundName, String interviewer, LocalDate heldOn, RoundResult result,
                            String notes) {
    }

    public record CandidateDetail(CandidateView candidate, List<RoundView> rounds, List<LetterView> letters) {
    }

    /**
     * {@code removingSoon}: open applications that the 12-month rule for inactive applications removes within
     * {@value #WARN_DAYS} days, unless something happens to them first.
     */
    public record Counts(Map<HiringStage, Long> byStage, long open, long removingSoon,
                         /** A3: how many came through the apply link, in every stage. */
                         long fromApplyLink) {
    }

    /** How far ahead the hiring manager is warned (owner, 2026-12-16). */
    public static final int WARN_DAYS = 30;

    private final CandidateRepository candidates;
    private final InterviewRoundRepository rounds;
    private final CampusRepository campuses;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final AuditLogService audit;
    private final EntityManager em;
    private final HiringLetterRepository letters;
    private final StoredFiles files;

    public HiringService(CandidateRepository candidates, InterviewRoundRepository rounds, CampusRepository campuses,
                         CurrentUser currentUser, SchoolClock clock, AuditLogService audit, EntityManager em,
                         HiringLetterRepository letters, StoredFiles files) {
        this.files = files;
        this.candidates = candidates;
        this.rounds = rounds;
        this.campuses = campuses;
        this.currentUser = currentUser;
        this.clock = clock;
        this.audit = audit;
        this.em = em;
        this.letters = letters;
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<CandidateView> list(String search, HiringStage stage, int page, int size) {
        return list(search, stage, null, page, size);
    }

    /** As above, and only those from one source when given (A3: "From apply link"). */
    @Transactional(readOnly = true)
    public PageResponse<CandidateView> list(String search, HiringStage stage, CandidateSource source, int page, int size) {
        String text = search == null || search.isBlank() ? "%" : "%" + search.strip().toLowerCase(Locale.ROOT) + "%";
        Set<HiringStage> stages = stage == null ? EnumSet.allOf(HiringStage.class) : EnumSet.of(stage);
        Set<CandidateSource> sources = source == null ? EnumSet.allOf(CandidateSource.class) : EnumSet.of(source);
        return PageResponse.from(candidates.search(text, stages, sources,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))), this::view);
    }

    @Transactional(readOnly = true)
    public Counts counts() {
        Map<HiringStage, Long> byStage = new EnumMap<>(HiringStage.class);
        for (HiringStage s : HiringStage.values()) {
            byStage.put(s, 0L);
        }
        for (Object[] row : candidates.countByStage()) {
            byStage.put((HiringStage) row[0], (Long) row[1]);
        }
        long open = byStage.entrySet().stream().filter(e -> e.getKey().isOpen()).mapToLong(Map.Entry::getValue).sum();
        long soon = candidates.staleOpen(inactiveSince(clock.today().plusDays(WARN_DAYS))).size();
        return new Counts(byStage, open, soon, candidates.countBySource(CandidateSource.APPLY_LINK));
    }

    @Transactional(readOnly = true)
    public CandidateDetail get(UUID id) {
        return detail(find(id));
    }

    // =====================================================================
    // Write
    // =====================================================================

    @Transactional
    public CandidateDetail add(CandidateRequest request) {
        if (request.consentHow() == null) {
            throw new BusinessRuleException("Record how the candidate agreed to the school's notice (DPDP Act).");
        }
        if (request.consentHow() == ConsentHow.APPLY_LINK) {
            throw new BusinessRuleException("Only the apply link records an agreement made on the apply link.");
        }
        LocalDate appliedOn = appliedOn(request.appliedOn());
        Candidate c = new Candidate(appliedOn);
        describe(c, request, appliedOn);
        c.consented(CandidateSource.OFFICE, request.consentHow(), HiringNotice.VERSION, Instant.now());
        c.keepOnFile(Boolean.TRUE.equals(request.keepOnFile()), Instant.now());
        c.setCampus(campus(request.campusId()));
        Candidate saved = candidates.saveAndFlush(c);
        // A branch admin's campus is filled in by the database (campus_default); read it back.
        em.refresh(saved);
        audit.record(ADDED, "HIRING_CANDIDATE", saved.getUuid().toString(), null,
                Map.of("appliedFor", saved.getAppliedFor()));
        log.info("Hiring: candidate {} added", saved.getId());
        return detail(saved);
    }

    @Transactional
    public CandidateDetail update(UUID id, CandidateRequest request) {
        Candidate c = find(id);
        sameVersion(c, request.version());
        if (c.getStage() == HiringStage.JOINED) {
            throw new BusinessRuleException(c.fullName() + " has joined; change their staff record instead.");
        }
        LocalDate appliedOn = appliedOn(request.appliedOn());
        if (appliedOn.isAfter(c.getStageOn()) && c.getStage() != HiringStage.APPLIED) {
            throw new BusinessRuleException("The day they applied cannot be after the day they reached their stage.");
        }
        describe(c, request, appliedOn);
        if (request.keepOnFile() != null) {
            c.keepOnFile(request.keepOnFile(), Instant.now());
        }
        if (request.campusId() != null || currentUser.principal().map(UserPrincipal::getCampusId).isEmpty()) {
            c.setCampus(campus(request.campusId()));
        }
        candidates.saveAndFlush(c);
        audit.record(CHANGED, "HIRING_CANDIDATE", c.getUuid().toString(), null, null);
        return detail(c);
    }

    @Transactional
    public CandidateDetail changeStage(UUID id, StageRequest request) {
        Candidate c = find(id);
        sameVersion(c, request.version());
        HiringStage from = c.getStage();
        HiringStage to = request.stage();
        if (to == HiringStage.JOINED) {
            throw new BusinessRuleException("A candidate becomes Joined by the joining step, which makes their staff record.");
        }
        if (!from.next().contains(to)) {
            throw new BusinessRuleException(from.isOpen()
                    ? "A candidate cannot go from " + label(from) + " to " + label(to) + "."
                    : c.fullName() + " is " + label(from) + "; that is final.");
        }
        c.moveTo(to, clock.today());
        candidates.saveAndFlush(c);
        audit.record(STAGE_CHANGED, "HIRING_CANDIDATE", c.getUuid().toString(), Map.of("stage", from.name()),
                Map.of("stage", to.name()));
        return detail(c);
    }

    @Transactional
    public void delete(UUID id) {
        Candidate c = find(id);
        if (c.getStage() == HiringStage.JOINED) {
            throw new BusinessRuleException(c.fullName() + " has joined, so the record is kept.");
        }
        if (letters.existsByCandidate(c)) {
            throw new BusinessRuleException(c.fullName() + " has letters issued, so the record is kept.");
        }
        String resume = c.getResumeKey();
        candidates.delete(c);
        candidates.flush();
        files.removed(c.getSchoolId(), resume);
        audit.record(DELETED, "HIRING_CANDIDATE", c.getUuid().toString(), Map.of("stage", c.getStage().name()), null);
    }

    /** The pay offered, a month (hiring:pay only). Not once the candidate is final. */
    @Transactional
    public CandidateDetail setPay(UUID id, PayRequest request) {
        Candidate c = find(id);
        sameVersion(c, request.version());
        if (!c.getStage().isOpen()) {
            throw new BusinessRuleException(c.fullName() + " is " + label(c.getStage()) + "; the pay can no longer be changed.");
        }
        c.setOfferedPay(request.offeredPay().setScale(2, java.math.RoundingMode.HALF_UP));
        candidates.saveAndFlush(c);
        audit.record(PAY_SET, "HIRING_CANDIDATE", c.getUuid().toString(), null, null);
        return detail(c);
    }

    @Transactional
    public CandidateDetail addRound(UUID candidateId, RoundRequest request) {
        Candidate c = find(candidateId);
        open(c);
        InterviewRound round = new InterviewRound(c);
        describe(round, request);
        rounds.saveAndFlush(round);
        return detail(c);
    }

    @Transactional
    public CandidateDetail updateRound(UUID roundId, RoundRequest request) {
        InterviewRound round = rounds.findByUuid(roundId).orElseThrow(() -> ResourceNotFoundException.of("Round", roundId));
        open(round.getCandidate());
        describe(round, request);
        rounds.saveAndFlush(round);
        return detail(round.getCandidate());
    }

    @Transactional
    public CandidateDetail deleteRound(UUID roundId) {
        InterviewRound round = rounds.findByUuid(roundId).orElseThrow(() -> ResourceNotFoundException.of("Round", roundId));
        Candidate c = round.getCandidate();
        open(c);
        rounds.delete(round);
        rounds.flush();
        return detail(c);
    }

    /**
     * Removes this school's Rejected and Withdrawn candidates, with their rounds, whose stage is at least
     * {@value #KEEP_MONTHS} months old; joined candidates never. With {@code dryRun} it only counts. Returns how many.
     * Run inside the school's tenant (the nightly job does).
     */
    @Transactional
    public int removeOld(LocalDate today, boolean dryRun) {
        List<Candidate> due = candidates.dueForRemoval(
                EnumSet.of(HiringStage.REJECTED, HiringStage.WITHDRAWN), today.minusMonths(KEEP_MONTHS));
        if (!dryRun && !due.isEmpty()) {
            candidates.deleteAll(due);
            candidates.flush();
            // Their resumes go too, once the removal is committed.
            due.forEach(c -> files.removed(c.getSchoolId(), c.getResumeKey()));
        }
        return due.size();
    }

    /**
     * DPDP (owner, 2026-12-16): removes this school's open applications (Applied, Shortlisted, Interview) with no
     * activity for {@value #KEEP_MONTHS} months, with their rounds and resumes, unless the candidate agreed to be kept
     * on file. Selected, Offer sent and Joined never. With {@code dryRun} it only counts. Returns how many. Letter
     * serials come from their own counters, so none is ever reused. Run inside the school's tenant.
     */
    @Transactional
    public int removeInactive(LocalDate today, boolean dryRun) {
        List<Candidate> due = candidates.staleOpen(inactiveSince(today));
        if (!dryRun && !due.isEmpty()) {
            candidates.deleteAll(due);
            candidates.flush();
            due.forEach(c -> files.removed(c.getSchoolId(), c.getResumeKey()));
        }
        return due.size();
    }

    /** The start of the day {@value #KEEP_MONTHS} months before {@code day}, in the school's time. */
    private Instant inactiveSince(LocalDate day) {
        return day.minusMonths(KEEP_MONTHS).atStartOfDay(clock.zone()).toInstant();
    }

    // =====================================================================

    private Candidate find(UUID id) {
        return candidates.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Candidate", id));
    }

    /** The version the person saw must still be the candidate's; else nothing is saved and they reload. */
    private static void sameVersion(Candidate c, Long seen) {
        if (seen == null || !seen.equals(c.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Candidate.class, c.getUuid());
        }
    }

    private static void open(Candidate c) {
        if (!c.getStage().isOpen()) {
            throw new BusinessRuleException(c.fullName() + " is " + label(c.getStage()) + "; rounds can no longer be changed.");
        }
    }

    private LocalDate appliedOn(LocalDate day) {
        if (day.isAfter(clock.today())) {
            throw new BusinessRuleException("The day they applied cannot be in the future.");
        }
        return day;
    }

    private static void describe(Candidate c, CandidateRequest r, LocalDate appliedOn) {
        c.describe(r.firstName().strip(), r.lastName().strip(), r.phone().strip(), blank(r.email()),
                r.appliedFor().strip(), r.staffType(), appliedOn, blank(r.notes()));
        c.background(blank(r.qualification()), r.experienceYears());
    }

    private void describe(InterviewRound round, RoundRequest r) {
        if (r.heldOn().isAfter(clock.today().plusYears(1))) {
            throw new BusinessRuleException("The day of the round is too far ahead.");
        }
        round.describe(r.roundName().strip(), r.interviewer().strip(), r.heldOn(), r.result(), blank(r.notes()));
    }

    /**
     * The campus chosen, or none (the whole school). A branch admin's own campus is filled in by the database, so
     * what they send is not used.
     */
    private Campus campus(UUID campusId) {
        if (currentUser.principal().map(UserPrincipal::getCampusId).isPresent() || campusId == null) {
            return null;
        }
        return campuses.findByUuid(campusId).orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
    }

    private CandidateDetail detail(Candidate c) {
        List<RoundView> list = new ArrayList<>();
        for (InterviewRound r : rounds.findByCandidateOrderByHeldOnAscIdAsc(c)) {
            list.add(new RoundView(r.getUuid(), r.getRoundName(), r.getInterviewer(), r.getHeldOn(), r.getResult(),
                    r.getNotes()));
        }
        boolean pay = currentUser.has(PAY);
        List<LetterView> issued = letters.findByCandidateOrderByIssuedOnDescIdDesc(c).stream()
                .map(l -> new LetterView(l.getUuid(), l.getKind(), l.getSerial(), l.getIssuedOn(), l.getIssuedBy(),
                        l.getJoiningOn(), l.getKind() != LetterKind.OFFER || pay))
                .toList();
        return new CandidateDetail(view(c), list, issued);
    }

    /** For the letters: the candidate, found within this school and campus. */
    Candidate findCandidate(UUID id) {
        return find(id);
    }

    /** For the letters: the version seen must still be the candidate's. */
    static void checkVersion(Candidate c, Long seen) {
        sameVersion(c, seen);
    }

    CandidateDetail detailOf(Candidate c) {
        return detail(c);
    }

    private CandidateView view(Candidate c) {
        Campus campus = c.getCampus();
        return new CandidateView(c.getUuid(), c.getFirstName(), c.getLastName(), c.fullName(), c.getPhone(),
                c.getEmail(), c.getAppliedFor(), c.getStaffType(), c.getAppliedOn(), c.getStage(), c.getStageOn(),
                List.copyOf(c.getStage().next()), campus == null ? null : campus.getUuid(),
                campus == null ? null : campus.getName(), c.getNotes(), c.getVersion() == null ? 0 : c.getVersion(),
                currentUser.has(PAY) ? c.getOfferedPay() : null,
                c.getStaff() == null ? null : c.getStaff().getUuid(),
                c.getStaff() == null ? null : c.getStaff().getEmployeeNumber(),
                c.getQualification(), c.getExperienceYears(),
                c.getResumeKey() == null ? null : new Resume(c.getResumeName(), c.getResumeType(), c.getResumeSize()),
                c.getSource(), c.getConsentAt(), c.getConsentHow(), c.getConsentNotice(),
                c.isKeepOnFile(), c.getKeepOnFileAt());
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    static String label(HiringStage stage) {
        return switch (stage) {
            case APPLIED -> "Applied";
            case SHORTLISTED -> "Shortlisted";
            case INTERVIEW -> "Interview";
            case SELECTED -> "Selected";
            case OFFER_SENT -> "Offer sent";
            case JOINED -> "Joined";
            case REJECTED -> "Rejected";
            case WITHDRAWN -> "Withdrawn";
        };
    }
}
