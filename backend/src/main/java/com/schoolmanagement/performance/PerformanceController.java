package com.schoolmanagement.performance;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Student performance (owner, 2026-12-16): read-only views by role, behind performance:read. */
@RestController
@RequestMapping("/api/v1/performance")
public class PerformanceController {

    private final PerformanceService service;

    public PerformanceController(PerformanceService service) {
        this.service = service;
    }

    @GetMapping("/school")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "The whole school by class this year: attendance, how many are below the minimum, published exam averages")
    public PerformanceService.SchoolView school() {
        return service.school();
    }

    @GetMapping("/leaderboard")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "Staff only: each class's top 10 in its latest published exam, as ranked on the results page")
    public List<PerformanceService.ClassBoard> leaderboard() {
        return service.leaderboard();
    }

    @GetMapping("/sections")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "The class sections this person may open: their own as class teacher, or all for the principal")
    public List<PerformanceService.SectionRef> mySections() {
        return service.mySections();
    }

    @GetMapping("/sections/{id}")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "One class: each student's attendance and marks subject by subject, and who needs attention")
    public PerformanceService.SectionView section(@PathVariable UUID id) {
        return service.section(id);
    }

    @GetMapping("/subjects")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "The subjects this person teaches this year, class by class")
    public List<PerformanceService.SubjectRef> mySubjects() {
        return service.mySubjects();
    }

    @GetMapping("/sections/{sectionId}/subjects/{subjectId}")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "One subject in one class: its published papers, the class average in each, each student's mark")
    public PerformanceService.SubjectView subject(@PathVariable UUID sectionId, @PathVariable UUID subjectId) {
        return service.subject(sectionId, subjectId);
    }
}
