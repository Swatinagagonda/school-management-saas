package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.subscription.SubscriptionGate;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The apply link, step A2 (owner, 2026-12-16): one link per school, shared anywhere (WhatsApp, status, a poster).
 * Candidates fill the form; each becomes an Applied candidate, from the apply link, with their agreement to the
 * school's notice (DPDP) recorded. The link's code is a long random string, never the school's number; the public
 * page finds its school from the code's hash alone (hiring_apply_link_index, like pay links). It works only while the
 * school has it switched on and can save (not read-only, not the demo). The same phone for the same post within 30
 * days is one application. Nothing about any other candidate is ever shown.
 */
@Service
public class HiringApplyService {

    private static final Logger log = LoggerFactory.getLogger(HiringApplyService.class);

    public static final int MAX_POSTS = 30;
    /** The same phone for the same post within this many days is one application. */
    public static final int SAME_APPLICATION_DAYS = 30;
    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9_-]{32,64}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]{2,}$");
    private static final String NOT_OPEN = "This application link is not open. Please ask the school for a new one.";
    private static final SecureRandom RANDOM = new SecureRandom();

    public record LinkSettings(boolean enabled, String link, List<String> openPosts, long version) {
    }

    public record SettingsRequest(boolean enabled, List<String> openPosts, Long version) {
    }

    /** What the public page shows: the school, its open posts and its notice. Nothing else. */
    public record PublicPage(String schoolName, boolean hasLogo, List<String> openPosts, HiringNotice.Notice notice) {
    }

    /** The candidate's form, as sent. */
    public record ApplyForm(String firstName, String lastName, String phone, String email, String post,
                            StaffType staffType, String qualification, Integer experienceYears, boolean agreed,
                            boolean keepOnFile, String website) {
    }

    private final HiringApplyLinkRepository links;
    private final CandidateRepository candidates;
    private final HiringResumeService resumes;
    private final SchoolRepository schools;
    private final SubscriptionGate gate;
    private final SchoolClock clock;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final FileStorage storage;
    private final String baseUrl;

    public HiringApplyService(HiringApplyLinkRepository links, CandidateRepository candidates, HiringResumeService resumes,
                              SchoolRepository schools, SubscriptionGate gate, SchoolClock clock, JdbcTemplate jdbc,
                              TransactionTemplate transaction, FileStorage storage,
                              @Value("${app.hiring.apply-base-url:${FRONTEND_BASE_URL:http://localhost:5173}}") String baseUrl) {
        this.links = links;
        this.candidates = candidates;
        this.resumes = resumes;
        this.schools = schools;
        this.gate = gate;
        this.clock = clock;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.storage = storage;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    // =====================================================================
    // The school's settings (hiring:manage)
    // =====================================================================

    @Transactional(readOnly = true)
    public LinkSettings settings() {
        return links.findFirstByOrderByIdAsc().map(this::view).orElse(new LinkSettings(false, null, List.of(), -1));
    }

    @Transactional
    public LinkSettings save(SettingsRequest request) {
        List<String> posts = cleanPosts(request.openPosts());
        if (request.enabled() && posts.isEmpty()) {
            throw new BusinessRuleException("Add at least one post that candidates can apply for.");
        }
        HiringApplyLink link = links.findFirstByOrderByIdAsc().orElse(null);
        if (link == null) {
            link = new HiringApplyLink(newCode());
        } else {
            sameVersion(link, request.version());
        }
        link.open(request.enabled(), posts);
        HiringApplyLink saved = links.saveAndFlush(link);
        index(saved.getCode());
        log.info("Hiring: apply link {} for school {}", saved.isEnabled() ? "open" : "closed", TenantContext.require());
        return view(saved);
    }

    /** A new code: the old link stops working at once. */
    @Transactional
    public LinkSettings renew(Long version) {
        HiringApplyLink link = links.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new BusinessRuleException("Save the apply link first."));
        sameVersion(link, version);
        link.newCode(newCode());
        HiringApplyLink saved = links.saveAndFlush(link);
        index(saved.getCode());
        log.info("Hiring: apply link renewed for school {}", TenantContext.require());
        return view(saved);
    }

    // =====================================================================
    // The public page and form (no sign-in)
    // =====================================================================

    public PublicPage page(String code) {
        return inSchoolOf(code, (link, school) -> new PublicPage(school.getName(), school.getLogoUrl() != null,
                link.openPosts(), HiringNotice.of(school.getName(), school.getEmail(), school.getPhone())));
    }

    /** The school's logo for the public page, or empty. */
    public Optional<byte[]> logo(String code) {
        return inSchoolOf(code, (link, school) -> school.getLogoUrl() == null
                ? Optional.<byte[]>empty() : storage.read(school.getId(), school.getLogoUrl()));
    }

    /**
     * One application. Returns true when a candidate was added; false when it was the same application again, or the
     * hidden spam trap was filled: the candidate sees the same thank-you either way.
     */
    public boolean apply(String code, ApplyForm form, String resumeName, byte[] resumeBytes) {
        if (form.website() != null && !form.website().isBlank()) {
            log.info("Hiring: apply link: a form with the spam trap filled was ignored");
            return false;
        }
        HiringResumeService.Checked resume = resumeBytes == null || resumeBytes.length == 0
                ? null : HiringResumeService.check(resumeName, resumeBytes);
        return inSchoolOf(code, (link, school) -> {
            Clean c = check(form, link.openPosts());
            long schoolId = school.getId();
            jdbc.queryForObject("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(?, ?))) held",
                    Integer.class, "hiring_apply:" + c.phoneDigits, schoolId);
            Integer same = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM hiring_candidates
                     WHERE source = 'APPLY_LINK'
                       AND regexp_replace(phone, '[^0-9]', '', 'g') = ?
                       AND lower(applied_for) = lower(?)
                       AND created_at >= ?""", Integer.class, c.phoneDigits, c.post,
                    java.sql.Timestamp.from(Instant.now().minus(SAME_APPLICATION_DAYS, ChronoUnit.DAYS)));
            if (same != null && same > 0) {
                log.info("Hiring: apply link: school {}: the same application again, not added", schoolId);
                return false;
            }
            Candidate candidate = new Candidate(clock.today(schoolId));
            candidate.describe(c.firstName, c.lastName, c.phone, c.email, c.post, form.staffType(), clock.today(schoolId), null);
            candidate.background(c.qualification, form.experienceYears());
            Instant now = Instant.now();
            candidate.consented(CandidateSource.APPLY_LINK, ConsentHow.APPLY_LINK, HiringNotice.VERSION, now);
            candidate.keepOnFile(form.keepOnFile(), now);
            if (resume != null) {
                resumes.store(candidate, resume);
            }
            candidates.saveAndFlush(candidate);
            log.info("Hiring: apply link: school {}: a candidate applied", schoolId);
            return true;
        });
    }

    // =====================================================================

    private record Clean(String firstName, String lastName, String phone, String phoneDigits, String email, String post,
                         String qualification) {
    }

    private static Clean check(ApplyForm f, List<String> openPosts) {
        if (!f.agreed()) {
            throw new BusinessRuleException("Please read the notice and tick that you agree.");
        }
        String first = required(f.firstName(), "Enter your first name.", 80);
        String last = required(f.lastName(), "Enter your last name.", 80);
        String phone = required(f.phone(), "Enter your phone number.", 30);
        if (!new PhoneNumber.Validator().isValid(phone, null)) {
            throw new BusinessRuleException("Enter a valid phone number.");
        }
        String email = optional(f.email(), 255);
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw new BusinessRuleException("Enter a valid email address, or leave it empty.");
        }
        String post = required(f.post(), "Choose the post you are applying for.", 100);
        String chosen = openPosts.stream().filter(p -> p.equalsIgnoreCase(post)).findFirst()
                .orElseThrow(() -> new BusinessRuleException("Choose one of the posts open now."));
        if (f.staffType() == null) {
            throw new BusinessRuleException("Choose the type of job.");
        }
        if (f.experienceYears() != null && (f.experienceYears() < 0 || f.experienceYears() > 60)) {
            throw new BusinessRuleException("Years of experience must be from 0 to 60.");
        }
        return new Clean(first, last, phone, phone.replaceAll("[^0-9]", ""), email, chosen, optional(f.qualification(), 200));
    }

    private static String required(String value, String message, int max) {
        String v = optional(value, max);
        if (v == null) {
            throw new BusinessRuleException(message);
        }
        return v;
    }

    private static String optional(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip().replaceAll("\\s+", " ");
        if (v.length() > max) {
            throw new BusinessRuleException("An answer is too long (at most " + max + " characters).");
        }
        return v;
    }

    /** The school of this code, its link open and the school able to save; else "not open". In that school. */
    private <T> T inSchoolOf(String code, java.util.function.BiFunction<HiringApplyLink, School, T> work) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new ResourceNotFoundException(NOT_OPEN);
        }
        List<Long> found = jdbc.queryForList("SELECT school_id FROM hiring_apply_link_index WHERE token_hash = ?",
                Long.class, hash(code));
        if (found.isEmpty()) {
            throw new ResourceNotFoundException(NOT_OPEN);
        }
        Long schoolId = found.getFirst();
        return TenantContext.runAs(schoolId, () -> transaction.execute(status -> {
            School school = schools.findById(schoolId).orElseThrow(() -> new ResourceNotFoundException(NOT_OPEN));
            HiringApplyLink link = links.findFirstByOrderByIdAsc()
                    .filter(l -> l.isEnabled() && l.getCode().equals(code))
                    .orElseThrow(() -> new ResourceNotFoundException(NOT_OPEN));
            if (school.isDemo() || !gate.permitsWrites(school)) {
                throw new ResourceNotFoundException(NOT_OPEN);
            }
            return work.apply(link, school);
        }));
    }

    private void index(String code) {
        jdbc.update("INSERT INTO hiring_apply_link_index (token_hash, school_id) VALUES (?, ?) "
                + "ON CONFLICT (school_id) DO UPDATE SET token_hash = EXCLUDED.token_hash, created_at = now()",
                hash(code), TenantContext.require());
    }

    private LinkSettings view(HiringApplyLink link) {
        return new LinkSettings(link.isEnabled(), baseUrl + "/apply/" + link.getCode(), link.openPosts(),
                link.getVersion() == null ? 0 : link.getVersion());
    }

    private static List<String> cleanPosts(List<String> posts) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String p : posts == null ? List.<String>of() : posts) {
            String v = HiringQuestionService.clean(p);
            if (v == null) {
                continue;
            }
            if (v.length() > 60) {
                throw new BusinessRuleException("A post's name can be at most 60 characters: " + v.substring(0, 60) + "…");
            }
            unique.putIfAbsent(v.toLowerCase(Locale.ROOT), v);
        }
        if (unique.size() > MAX_POSTS) {
            throw new BusinessRuleException("At most " + MAX_POSTS + " posts can be open at once.");
        }
        return new ArrayList<>(unique.values());
    }

    private static void sameVersion(HiringApplyLink link, Long seen) {
        if (seen == null || !seen.equals(link.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(HiringApplyLink.class, link.getId());
        }
    }

    private static String newCode() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
