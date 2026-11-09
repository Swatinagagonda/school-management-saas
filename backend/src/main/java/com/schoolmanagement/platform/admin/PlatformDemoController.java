package com.schoolmanagement.platform.admin;

import com.schoolmanagement.platform.demo.DemoCleanup;
import com.schoolmanagement.platform.demo.DemoHistory;
import com.schoolmanagement.platform.demo.DemoRebuildService;
import com.schoolmanagement.platform.school.SchoolRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The demo school, for the Super Admin (owner, 2026-11-09): which copy is
 * live, the history of rebuilds and cleanups, and "Rebuild demo school now".
 * Platform accounts with platform:manage only.
 */
@RestController
@RequestMapping("/api/v1/platform/demo")
@PreAuthorize(PlatformAccess.SUPER_ADMIN)
@Tag(name = "Super Admin", description = "Schools, subscriptions, payments and platform settings")
public class PlatformDemoController {

    public record DemoStatus(String liveDemoId, Instant liveReadyAt, boolean running, boolean nightlyOn,
                             List<DemoHistory.Entry> history) {
    }

    private final DemoRebuildService rebuilds;
    private final DemoCleanup cleanup;
    private final DemoHistory history;
    private final SchoolRepository schools;
    private final PlatformSchoolService platformSchools;

    public PlatformDemoController(DemoRebuildService rebuilds, DemoCleanup cleanup, DemoHistory history,
                                  SchoolRepository schools, PlatformSchoolService platformSchools) {
        this.rebuilds = rebuilds;
        this.cleanup = cleanup;
        this.history = history;
        this.schools = schools;
        this.platformSchools = platformSchools;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "The live demo copy, whether a rebuild is running, and the latest history")
    public DemoStatus status() {
        Long live = cleanup.liveCopyId();
        var school = live == null ? null : schools.findById(live).orElse(null);
        return new DemoStatus(school == null ? null : school.getSchoolId(), school == null ? null : school.getDemoReadyAt(),
                history.running(), rebuilds.nightlyOn(), history.latest(20));
    }

    @PostMapping("/rebuild")
    @Operation(summary = "Rebuild the demo school now, in the background; refused while one is running")
    public ResponseEntity<Map<String, String>> rebuild() {
        rebuilds.startInBackground(platformSchools.signedInName());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("message",
                "The demo rebuild has started. It takes a few minutes; the history below shows when it is done."));
    }
}
