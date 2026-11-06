package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The letterhead of the server's PDFs, for the signed-in school and person (owner, 2026-11-06): the same
 * lines as the browser printouts, the logo's bytes, the watermark switch, and "Printed on … by …".
 */
@Service
public class PrintLetterheadService {

    private static final DateTimeFormatter PRINTED = DateTimeFormatter.ofPattern("dd-MM-yyyy, h:mm a", Locale.ENGLISH);

    private final SchoolRepository schools;
    private final FileStorage files;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final SchoolClock clock;

    public PrintLetterheadService(SchoolRepository schools, FileStorage files, UserRepository users,
                                  CurrentUser currentUser, SchoolClock clock) {
        this.schools = schools;
        this.files = files;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PdfLetterhead.Head head() {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId).orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        Letterhead letterhead = FeePrintService.letterhead(school);
        byte[] logo = Optional.ofNullable(school.getLogoUrl()).flatMap(key -> files.read(schoolId, key)).orElse(null);
        String when = ZonedDateTime.ofInstant(clock.now(), clock.zone()).format(PRINTED)
                .replace("AM", "am").replace("PM", "pm");
        String who = Optional.ofNullable(currentUser.id()).flatMap(users::findById).map(u -> u.fullName()).orElse(null);
        return new PdfLetterhead.Head(
                letterhead.name(),
                joined(", ", letterhead.address(), letterhead.city()),
                joined("   ·   ", blank(letterhead.phone()) ? null : "Phone: " + letterhead.phone(),
                        blank(letterhead.email()) ? null : "Email: " + letterhead.email()),
                numbers(letterhead),
                logo,
                letterhead.watermark(),
                who == null ? "Printed on " + when : "Printed on " + when + " by " + who);
    }

    /** "Affiliation No. 830123 · UDISE 29200100101", or null when neither is set. */
    public static String numbers(Letterhead letterhead) {
        return joined("   ·   ",
                blank(letterhead.affiliationNumber()) ? null : "Affiliation No. " + letterhead.affiliationNumber(),
                blank(letterhead.udiseCode()) ? null : "UDISE " + letterhead.udiseCode());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String joined(String between, String... parts) {
        String joined = Stream.of(parts).filter(p -> !blank(p)).collect(Collectors.joining(between));
        return joined.isEmpty() ? null : joined;
    }
}
