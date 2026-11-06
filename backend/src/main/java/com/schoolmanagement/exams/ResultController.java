package com.schoolmanagement.exams;

import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.MarkCorrectionDtos;
import com.schoolmanagement.exams.dto.MarksSheetResponse;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.dto.SaveMarksResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Entering marks and reading results.
 *
 * <p><strong>The annotations are not the whole authorisation story.</strong>
 * Every teacher holds {@code marks:enter}, so {@code @PreAuthorize} only
 * establishes that the caller enters marks somewhere.
 * {@link MarksAuthorizer}, called inside the service, decides whether they may
 * enter marks for <em>this subject in this section</em> — a stricter rule than
 * attendance's, because marks are subject expertise rather than a register the
 * form tutor owns.
 *
 * <p>Reading results additionally depends on publication (EXM-8): before it,
 * an unpublished exam is reported as not found to anyone without
 * {@code result:read}.
 */
@RestController
@RequestMapping("/api/v1/results")
@Tag(name = "Results", description = "Marks entry, marksheets and ranked results")
public class ResultController {

    private final MarksService marksService;
    private final ResultService resultService;
    private final MarkCorrectionService corrections;

    public ResultController(MarksService marksService, ResultService resultService,
                            MarkCorrectionService corrections) {
        this.marksService = marksService;
        this.resultService = resultService;
        this.corrections = corrections;
    }

    @GetMapping("/marks-sheet")
    @PreAuthorize("hasAuthority('marks:enter')")
    @Operation(summary = "The entry grid for one paper and section, pre-filled with existing marks")
    public ResponseEntity<MarksSheetResponse> marksSheet(
            @RequestParam UUID scheduleId,
            @RequestParam UUID sectionId) {

        return ResponseEntity.ok(marksService.marksSheet(scheduleId, sectionId));
    }

    @PostMapping("/marks")
    @PreAuthorize("hasAuthority('marks:enter')")
    @Operation(summary = "Save a whole grid; re-saving updates in place and never duplicates")
    public ResponseEntity<SaveMarksResponse> saveMarks(
            @RequestParam UUID sectionId,
            @Valid @RequestBody SaveMarksRequest request) {

        return ResponseEntity.ok(marksService.save(request, sectionId));
    }

    @GetMapping("/exams/{examId}/sections/{sectionId}")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Ranked results for one section (EXM-5, EXM-7)")
    public ResponseEntity<ClassResultResponse> classResults(
            @PathVariable UUID examId, @PathVariable UUID sectionId) {

        return ResponseEntity.ok(resultService.classResults(examId, sectionId));
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Every published exam a student sat, in every school year, with percentage, grade and outcome")
    public ResponseEntity<java.util.List<com.schoolmanagement.exams.dto.StudentExamResult>> studentHistory(
            @PathVariable UUID studentId) {

        return ResponseEntity.ok(resultService.studentHistory(studentId));
    }

    @GetMapping("/exams/{examId}/students/{studentId}")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "One student's full result, with subject lines, grade and rank")
    public ResponseEntity<StudentResultResponse> studentResult(
            @PathVariable UUID examId, @PathVariable UUID studentId) {

        return ResponseEntity.ok(resultService.studentResult(examId, studentId));
    }

    @PostMapping("/corrections")
    @PreAuthorize("hasAuthority('marks:correct')")
    @Operation(summary = "Correct one mark on a published exam, with a reason; recorded and told to the family")
    public ResponseEntity<MarkCorrectionDtos.Outcome> correct(@Valid @RequestBody MarkCorrectionDtos.Request request) {
        return ResponseEntity.ok(corrections.correct(request));
    }

    @GetMapping("/exams/{examId}/corrections")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Every correction made to an exam after publication, oldest first")
    public ResponseEntity<List<MarkCorrectionDtos.Entry>> corrections(@PathVariable UUID examId) {
        return ResponseEntity.ok(corrections.history(examId));
    }
}
