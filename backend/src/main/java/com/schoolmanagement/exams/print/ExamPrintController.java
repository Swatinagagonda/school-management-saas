package com.schoolmanagement.exams.print;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * The exam printouts. Date sheets and admit cards are for whoever runs the
 * exams ({@code exam:manage}); marksheets and the tabulation sheet for anyone
 * who may read results ({@code result:read}), published results only.
 */
@RestController
@RequestMapping("/api/v1/exam-prints")
@Tag(name = "Exam printouts", description = "Date sheet, admit cards, marksheets, tabulation sheet")
public class ExamPrintController {

    private final ExamPrintService prints;
    private final CombinedResultService combined;

    public ExamPrintController(ExamPrintService prints, CombinedResultService combined) {
        this.prints = prints;
        this.combined = combined;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Whether marksheets print the position")
    public ResponseEntity<ExamPrints.Settings> settings() {
        return ResponseEntity.ok(prints.settings());
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Choose whether marksheets print the position")
    public ResponseEntity<ExamPrints.Settings> updateSettings(@RequestBody ExamPrints.Settings request) {
        return ResponseEntity.ok(prints.updateSettings(request));
    }

    @GetMapping("/exams/{examId}/timetable")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "The exam's date sheet, for every class or one")
    public ResponseEntity<ExamPrints.Timetable> timetable(@PathVariable UUID examId,
                                                          @RequestParam(required = false) UUID classId) {
        return ResponseEntity.ok(prints.timetable(examId, classId));
    }

    @GetMapping("/exams/{examId}/admit-cards")
    @PreAuthorize("hasAuthority('exam:manage')")
    @Operation(summary = "Admit cards for a class or one section, in roll order")
    public ResponseEntity<ExamPrints.AdmitCards> admitCards(@PathVariable UUID examId,
                                                            @RequestParam(required = false) UUID classId,
                                                            @RequestParam(required = false) UUID sectionId) {
        return ResponseEntity.ok(prints.admitCards(examId, classId, sectionId));
    }

    @GetMapping("/exams/{examId}/marksheets")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "Marksheets for a section, or one student; published results only")
    public ResponseEntity<ExamPrints.Marksheets> marksheets(@PathVariable UUID examId,
                                                            @RequestParam UUID sectionId,
                                                            @RequestParam(required = false) UUID studentId) {
        return ResponseEntity.ok(prints.marksheets(examId, sectionId, studentId));
    }

    @GetMapping("/exams/{examId}/tabulation")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "The section's tabulation sheet and position holders; published results only")
    public ResponseEntity<ExamPrints.Tabulation> tabulation(@PathVariable UUID examId,
                                                            @RequestParam UUID sectionId) {
        return ResponseEntity.ok(prints.tabulation(examId, sectionId));
    }

    @GetMapping("/combined")
    @PreAuthorize("hasAuthority('result:read')")
    @Operation(summary = "The combined result card: several published exams of the session, by weightage")
    public ResponseEntity<ExamPrints.CombinedResult> combined(@RequestParam UUID sectionId,
                                                              @RequestParam List<UUID> examIds,
                                                              @RequestParam(required = false) UUID studentId) {
        return ResponseEntity.ok(combined.combined(sectionId, examIds, studentId));
    }
}
