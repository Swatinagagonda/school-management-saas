package com.schoolmanagement.exams;

import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.ExamStatusRequest;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.GradeBandResponse;
import com.schoolmanagement.exams.dto.GradingPresetResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Exams, their papers, and the school's grading scale.
 *
 * <p>No school id parameter anywhere: the tenant comes from the verified
 * token, Hibernate filters every query by it, and a PostgreSQL policy enforces
 * the same rule independently.
 *
 * <p>Three permissions divide three jobs. {@code exam:manage} sets exams up.
 * {@code marks:publish} releases results, and is deliberately separate --
 * scheduling an exam and telling every family their child's marks are not the
 * same decision. {@code result:read} merely looks.
 */
@RestController
@RequestMapping("/api/v1/exams")
@Tag(name = "Exams", description = "Exams, papers and grade bands")
public class ExamController {

    private final ExamService examService;
    private final GradingService gradingService;

    public ExamController(ExamService examService, GradingService gradingService) {
        this.examService = examService;
        this.gradingService = gradingService;
    }

    // ----------------------------------------------------------------- exams

    @GetMapping
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Exams in the current session, with marks-entry progress")
    public ResponseEntity<List<ExamResponse>> list() {
        return ResponseEntity.ok(examService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "One exam")
    public ResponseEntity<ExamResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(examService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Create an exam in the current session")
    public ResponseEntity<ExamResponse> create(@Valid @RequestBody ExamRequest request) {
        ExamResponse created = examService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/exams/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Update an exam; refused once published")
    public ResponseEntity<ExamResponse> update(@PathVariable UUID id,
                                               @Valid @RequestBody ExamRequest request) {
        return ResponseEntity.ok(examService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Move an exam between working states; publishing has its own endpoint")
    public ResponseEntity<ExamResponse> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody ExamStatusRequest request) {
        return ResponseEntity.ok(examService.changeStatus(id, request));
    }

    /**
     * EXM-8. Separate from the status endpoint and behind its own permission,
     * so someone who may run exams cannot release results without also holding
     * {@code marks:publish}.
     */
    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('marks:publish')")
    @Operation(summary = "Release results to families; one-way, and marks become read-only")
    public ResponseEntity<ExamResponse> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(examService.publish(id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Delete an exam; refused once published or once marks exist")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        examService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- papers

    @GetMapping("/{id}/schedules")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Every paper in an exam")
    public ResponseEntity<List<ExamScheduleResponse>> schedules(@PathVariable UUID id) {
        return ResponseEntity.ok(examService.schedules(id));
    }

    @PostMapping("/{id}/schedules")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Schedule a paper; the subject must be in that class's curriculum")
    public ResponseEntity<ExamScheduleResponse> addSchedule(
            @PathVariable UUID id, @Valid @RequestBody ExamScheduleRequest request) {
        return ResponseEntity.ok(examService.addSchedule(id, request));
    }

    @DeleteMapping("/schedules/{scheduleId}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Remove a paper; refused once marks have been entered")
    public ResponseEntity<Void> deleteSchedule(@PathVariable UUID scheduleId) {
        examService.deleteSchedule(scheduleId);
        return ResponseEntity.noContent().build();
    }

    // ----------------------------------------------------------- grade bands

    @GetMapping("/grade-bands")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "The school's grading scale, highest band first")
    public ResponseEntity<List<GradeBandResponse>> gradeBands() {
        return ResponseEntity.ok(gradingService.list());
    }

    @GetMapping("/grade-bands/presets")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Ready-made grading scales (CBSE, Karnataka State Board)")
    public ResponseEntity<List<GradingPresetResponse>> gradingPresets() {
        return ResponseEntity.ok(gradingService.presets());
    }

    @PostMapping("/grade-bands/presets/{preset}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Replace the school's grading scale with a ready-made one")
    public ResponseEntity<List<GradeBandResponse>> applyGradingPreset(@PathVariable GradingPreset preset) {
        return ResponseEntity.ok(gradingService.applyPreset(preset));
    }

    @PostMapping("/grade-bands")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Add a grade band; overlapping ranges are refused")
    public ResponseEntity<GradeBandResponse> createBand(
            @Valid @RequestBody GradeBandRequest request) {
        return ResponseEntity.ok(gradingService.create(request));
    }

    @PutMapping("/grade-bands/{bandId}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Update a grade band")
    public ResponseEntity<GradeBandResponse> updateBand(
            @PathVariable UUID bandId, @Valid @RequestBody GradeBandRequest request) {
        return ResponseEntity.ok(gradingService.update(bandId, request));
    }

    @DeleteMapping("/grade-bands/{bandId}")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Remove a grade band")
    public ResponseEntity<Void> deleteBand(@PathVariable UUID bandId) {
        gradingService.delete(bandId);
        return ResponseEntity.noContent().build();
    }
}
