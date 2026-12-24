package com.schoolmanagement.people.hiring;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nightly (owner, 2026-12-15): in every school, Rejected and Withdrawn candidates are removed with their rounds
 * 12 months after that stage; joined candidates never are. Since 2026-12-16 (DPDP), open applications with no
 * activity for 12 months go too, unless the candidate agreed to be kept on file; Selected and later never. The count is logged per school, never names. Every school
 * is included, read-only ones too: keeping personal details no longer needed is not the school's choice.
 */
@Component
public class HiringRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(HiringRetentionJob.class);

    private final SchoolRepository schools;
    private final HiringService hiring;
    private final SchoolClock clock;

    public HiringRetentionJob(SchoolRepository schools, HiringService hiring, SchoolClock clock) {
        this.schools = schools;
        this.hiring = hiring;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.hiring.retention-cron:0 40 2 * * *}", zone = "Asia/Kolkata")
    public void nightly() {
        int total = 0;
        for (School school : schools.findAll()) {
            try {
                total += runFor(school.getId(), false) + runInactiveFor(school.getId(), false);
            } catch (RuntimeException failure) {
                log.error("Hiring retention failed for school {}; it is tried again tomorrow", school.getId(), failure);
            }
        }
        log.info("Hiring retention: removed {} candidate(s) in all (rejected or withdrawn, and inactive applications)", total);
    }

    /** One school; with {@code dryRun} it only counts. */
    public int runFor(Long schoolId, boolean dryRun) {
        int removed = TenantContext.runAs(schoolId, () -> hiring.removeOld(clock.today(), dryRun));
        if (removed > 0) {
            log.info("Hiring retention: school {}: {} {} rejected or withdrawn candidate(s) older than {} months",
                    schoolId, dryRun ? "would remove" : "removed", removed, HiringService.KEEP_MONTHS);
        }
        return removed;
    }

    /** One school's open applications with no activity for 12 months, not kept on file; with {@code dryRun} it only counts. */
    public int runInactiveFor(Long schoolId, boolean dryRun) {
        int removed = TenantContext.runAs(schoolId, () -> hiring.removeInactive(clock.today(), dryRun));
        if (removed > 0) {
            log.info("Hiring retention: school {}: {} {} application(s) with no activity for {} months",
                    schoolId, dryRun ? "would remove" : "removed", removed, HiringService.KEEP_MONTHS);
        }
        return removed;
    }
}
