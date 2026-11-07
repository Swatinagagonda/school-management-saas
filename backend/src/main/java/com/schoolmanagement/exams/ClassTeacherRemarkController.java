package com.schoolmanagement.exams;

import com.schoolmanagement.exams.dto.RemarkDtos.RemarkRow;
import com.schoolmanagement.exams.dto.RemarkDtos.RemarksSheet;
import com.schoolmanagement.exams.dto.RemarkDtos.SaveRemarkRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/results")
@Tag(name = "Class teacher's remarks", description = "One remark per student per exam, printed on the marksheet")
public class ClassTeacherRemarkController {

    private final ClassTeacherRemarkService remarks;

    public ClassTeacherRemarkController(ClassTeacherRemarkService remarks) {
        this.remarks = remarks;
    }

    @GetMapping("/exams/{examId}/sections/{sectionId}/remarks")
    @PreAuthorize("hasAnyAuthority('marks:enter', 'result:read')")
    @Operation(summary = "The section's students with their class teacher's remark, and whether you may write them")
    public RemarksSheet forSection(@PathVariable UUID examId, @PathVariable UUID sectionId) {
        return remarks.forSection(examId, sectionId);
    }

    @PutMapping("/exams/{examId}/students/{studentId}/remark")
    @PreAuthorize("hasAnyAuthority('marks:enter', 'exam:manage')")
    @Operation(summary = "Save a student's remark (the class teacher, or an exam manager); empty removes it")
    public RemarkRow save(@PathVariable UUID examId, @PathVariable UUID studentId,
                          @Valid @RequestBody SaveRemarkRequest request) {
        return remarks.save(examId, studentId, request.remark());
    }
}
