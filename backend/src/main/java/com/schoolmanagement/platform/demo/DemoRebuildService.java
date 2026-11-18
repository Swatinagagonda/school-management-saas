package com.schoolmanagement.platform.demo;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Rebuilds the demo school (owner, 2026-11-09).
 *
 * <ol>
 *   <li>Takes the lock (one RUNNING row); a second rebuild is told one is running.</li>
 *   <li>Builds a complete new copy. Visitors keep using the previous copy meanwhile.</li>
 *   <li>Only when the copy is complete is it marked ready, and the demo sign-in
 *       switches to it. If the build fails, the half-built copy is deleted and
 *       the previous copy stays live.</li>
 *   <li>Cleans up demo copies older than 7 days, never the live one ({@link DemoCleanup}).</li>
 *   <li>Writes the result to the history and releases the lock.</li>
 * </ol>
 * Nightly at 3 am India time only when DEMO_NIGHTLY_REBUILD=true (off by
 * default); the Super Admin can also start one by hand.
 */
@Service
public class DemoRebuildService {

    private static final Logger log = LoggerFactory.getLogger(DemoRebuildService.class);

    public record Outcome(boolean built, String demoId, String detail, DemoCleanup.Result cleanup) {
    }

    private final DemoSchoolBuilder builder;
    private final DemoCleanup cleanup;
    private final DemoHistory history;
    private final SchoolRepository schools;
    private final TransactionTemplate tx;
    private final boolean nightly;
    private final ExecutorService background = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "demo-rebuild");
        t.setDaemon(true);
        return t;
    });

    public DemoRebuildService(DemoSchoolBuilder builder, DemoCleanup cleanup, DemoHistory history,
                              SchoolRepository schools, TransactionTemplate tx,
                              @Value("${app.demo.nightly-rebuild:false}") boolean nightly) {
        this.builder = builder;
        this.cleanup = cleanup;
        this.history = history;
        this.schools = schools;
        this.tx = tx;
        this.nightly = nightly;
    }

    public boolean nightlyOn() {
        return nightly;
    }

    /** Nightly, only when switched on in .env. */
    @Scheduled(cron = "${app.demo.rebuild-cron:0 0 3 * * *}", zone = "Asia/Kolkata")
    public void nightlyRebuild() {
        if (!nightly) {
            return;
        }
        try {
            rebuildNow(DemoHistory.StartedBy.NIGHTLY, "Nightly rebuild");
        } catch (DemoHistory.AlreadyRunningException running) {
            log.info("Nightly demo rebuild skipped: one is already running");
        }
    }

    /**
     * By hand: takes the lock now (so a second press is refused at once), then
     * builds in the background. The history shows how it went.
     */
    public void startInBackground(String doneBy) {
        long run = history.startRebuild(DemoHistory.StartedBy.BY_HAND, doneBy);
        background.submit(() -> {
            try {
                carryOut(run, DemoHistory.StartedBy.BY_HAND, doneBy);
            } catch (RuntimeException unexpected) {
                log.error("Demo rebuild failed unexpectedly", unexpected);
            }
        });
    }

    /** The whole rebuild, here and now (the nightly job and the tests). */
    public Outcome rebuildNow(DemoHistory.StartedBy by, String doneBy) {
        long run = history.startRebuild(by, doneBy);
        return carryOut(run, by, doneBy);
    }

    private Outcome carryOut(long run, DemoHistory.StartedBy by, String doneBy) {
        Instant began = Instant.now();
        DemoSchoolBuilder.Progress progress = new DemoSchoolBuilder.Progress();
        boolean built = false;
        String demoId = null;
        String detail = "Stopped unexpectedly.";
        DemoCleanup.Result cleaned = null;
        try {
            int leftovers = cleanup.removeHalfBuilt();
            if (leftovers > 0) {
                log.info("Removed {} half-built demo cop{} from earlier builds", leftovers, leftovers == 1 ? "y" : "ies");
            }
            try {
                long schoolId = builder.build(progress, step -> log.info("Demo rebuild: {}", step));
                demoId = tx.execute(s -> {
                    School school = schools.findById(schoolId).orElseThrow();
                    school.markDemoReady(Instant.now());
                    return schools.save(school).getSchoolId();
                });
                built = true;
                detail = "Built %s in %d s; the demo sign-in now opens it."
                        .formatted(demoId, Duration.between(began, Instant.now()).toSeconds());
            } catch (RuntimeException failed) {
                log.error("Demo rebuild failed; the previous copy stays live", failed);
                detail = "Build failed, the previous copy stays live: " + failed.getMessage();
                // Its own half-built copy goes right away (owner, 2026-11-09).
                if (progress.schoolId() != null) {
                    try {
                        cleanup.deleteCopy(progress.schoolId());
                        detail += " The half-built copy was removed.";
                    } catch (RuntimeException notRemoved) {
                        log.error("Could not remove the half-built demo copy {}", progress.schoolId(), notRemoved);
                        detail += " The half-built copy could not be removed yet; the next rebuild removes it first.";
                    }
                }
            }
            cleaned = cleanup.cleanup(by, doneBy, Instant.now());
        } finally {
            history.finishRebuild(run, built, progress.schoolId(), demoId, detail);
        }
        return new Outcome(built, demoId, detail, cleaned);
    }
}
